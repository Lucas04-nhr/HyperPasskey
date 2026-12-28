package pro.dotslash.hypernative;

import android.content.ComponentName;
import android.content.ContentProvider;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.os.Binder;
import android.os.Bundle;
import android.util.Log;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;

import io.github.libxposed.api.XposedModule;

/**
 * Restores native Android behaviour on HyperOS (CN):
 * - DocumentsUI file picker instead of Xiaomi File Manager,
 * - third-party passkey / credential providers (replacement for HyperPasskey).
 * Entry class of the libxposed module, listed in META-INF/xposed/java_init.list.
 */
public class Hook extends XposedModule {
    static final String TAG = "HyperNative";
    static final String SELF = "pro.dotslash.hypernative";
    /** GET_secure key for which the hooks in system_server return {@link #HOOK_PRINT} to the module UI. */
    static final String HOOK_PRINT_KEY = "hyperpasskey_hook_print";
    /** Fingerprint of the hook code, filled in by the Gradle build (buildSrc). */
    static final String HOOK_PRINT = "@HOOK_PRINT@";

    static final String GMS_CHOOSER = "com.google.android.gms/.identitycredentials.ui.CredentialChooserActivity";
    static final String GMS_HYBRID = "com.google.android.gms/.auth.api.credentials.credman.service.RemoteService";
    static final Set<String> PROVIDER_KEYS = new HashSet<>(Arrays.asList(
            "autofill_service", "credential_service", "credential_service_primary"));

    private volatile SharedPreferences prefs;
    private final Set<String> hookedPackages = new HashSet<>();

    /** Remote preferences are cached by the framework and updated live when the module UI writes them. */
    private boolean on(String key) {
        try {
            SharedPreferences p = prefs;
            if (p == null) prefs = p = getRemotePreferences(Prefs.FILE);
            return p.getBoolean(key, true);
        } catch (Throwable t) {
            return true; // default: everything enabled
        }
    }

    static void log(String msg) {
        Log.i(TAG, msg);
    }

    static void warn(String msg, Throwable t) {
        Log.w(TAG, msg, t);
    }

    @Override
    public void onModuleLoaded(ModuleLoadedParam param) {
        // Fetch now, so that hooks do not make the first IPC while holding system_server locks.
        on(Prefs.NATIVE_PICKER);
    }

    @Override
    public void onSystemServerStarting(SystemServerStartingParam param) {
        log("system_server: starting");
        hookSystemServer(param.getClassLoader());
    }

    @Override
    public void onPackageReady(PackageReadyParam param) {
        String pkg = param.getPackageName();
        // Frameworks may report a package again when its class loader is updated (split APKs).
        synchronized (hookedPackages) {
            if (!hookedPackages.add(pkg)) return;
        }
        ClassLoader cl = param.getClassLoader();
        if ("com.android.settings".equals(pkg)) {
            hookSettings(cl);
        } else if ("com.miui.securitycenter".equals(pkg)) {
            hookSecurityCenter();
        } else if ("com.xiaomi.scanner".equals(pkg)) {
            hookScanner(cl);
        } else if ("com.android.providers.settings".equals(pkg)) {
            hookSettingsProvider(cl);
        }
    }

    // ---------------------------------------------------------------- reflection helpers

    static Class<?> findClass(String name, ClassLoader cl) throws ClassNotFoundException {
        return Class.forName(name, false, cl);
    }

    static Class<?> findClassIfExists(String name, ClassLoader cl) {
        try {
            return findClass(name, cl);
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
    }

    static Field findField(Class<?> cls, String name) throws NoSuchFieldException {
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
            }
        }
        throw new NoSuchFieldException(cls.getName() + "#" + name);
    }

    /** Calls the first method with this name that accepts the arguments, searching superclasses. */
    static Object callMethod(Object target, String name, Object... args) throws Throwable {
        for (Class<?> c = target.getClass(); c != null; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (!m.getName().equals(name) || !accepts(m.getParameterTypes(), args)) continue;
                m.setAccessible(true);
                try {
                    return m.invoke(target, args);
                } catch (InvocationTargetException e) {
                    throw e.getCause();
                }
            }
        }
        throw new NoSuchMethodException(target.getClass().getName() + "#" + name);
    }

    /** Reference parameters only: no caller passes primitives. */
    private static boolean accepts(Class<?>[] types, Object[] args) {
        if (types.length != args.length) return false;
        for (int i = 0; i < types.length; i++) {
            if (args[i] == null ? types[i].isPrimitive() : !types[i].isInstance(args[i])) return false;
        }
        return true;
    }

    /** Hooks every method with this name declared by the class itself and returns how many there are. */
    private int hookAllMethods(Class<?> cls, String name, Hooker hooker) {
        int n = 0;
        for (Method m : cls.getDeclaredMethods()) {
            if (!m.getName().equals(name)) continue;
            hook(m).intercept(hooker);
            n++;
        }
        return n;
    }

    // ---------------------------------------------------------------- system_server

    private void hookSystemServer(ClassLoader cl) {
        // File picker: ActivityTaskManagerServiceImpl.mayReferToFileExplore rewrites OPEN_DOCUMENT
        // to hyper.intent.action.OPEN_DOCUMENT in com.android.fileexplorer.
        try {
            Class<?> atms = findClass("com.android.server.wm.ActivityTaskManagerServiceImpl", cl);
            int n = hookAllMethods(atms, "mayReferToFileExplore", chain -> {
                List<Object> args = chain.getArgs();
                if (on(Prefs.NATIVE_PICKER) && !args.isEmpty() && args.get(0) instanceof Intent) {
                    return args.get(0);
                }
                return chain.proceed();
            });
            log("system: file picker hooks=" + n);
        } catch (Throwable t) {
            warn("system: file picker hook failed", t);
        }

        // Credential chooser UI: use Google's (Xiaomi leaves the OEM component empty on CN builds).
        try {
            Class<?> factory = findClass("android.credentials.selection.IntentFactory", cl);
            int n = hookAllMethods(factory, "getOemOverrideComponentName", chain -> {
                ComponentName cn = on(Prefs.GMS_CHOOSER) ? overrideChooser(chain.getArgs(), cl) : null;
                return cn != null ? cn : chain.proceed();
            });
            log("system: credential chooser hooks=" + n);
        } catch (Throwable t) {
            warn("system: credential chooser hook failed", t);
        }

        // Hybrid (cross-device) passkeys: Xiaomi points config to com.miui.passwords.
        try {
            Class<?> session = findClass("com.android.server.credentials.RequestSession", cl);
            Field hybrid = findField(session, "mHybridService");
            int n = 0;
            for (Constructor<?> c : session.getDeclaredConstructors()) {
                hook(c).intercept(chain -> {
                    Object result = chain.proceed();
                    if (on(Prefs.GMS_HYBRID)) {
                        try {
                            hybrid.set(chain.getThisObject(), GMS_HYBRID);
                        } catch (Throwable t) {
                            warn("system: set mHybridService failed", t);
                        }
                    }
                    return result;
                });
                n++;
            }
            log("system: hybrid service hooks=" + n);
        } catch (Throwable t) {
            warn("system: hybrid service hook failed", t);
        }
    }

    /** Returns Google's chooser after recording it in the result builder, or null to keep the default. */
    private static ComponentName overrideChooser(List<Object> args, ClassLoader cl) {
        if (args.size() < 2 || !(args.get(0) instanceof Context)) return null;
        try {
            ComponentName cn = ComponentName.unflattenFromString(GMS_CHOOSER);
            if (!isUsable((Context) args.get(0), cn)) return null;
            Object builder = args.get(1);
            callMethod(builder, "setOemUiPackageName", cn.getPackageName());
            Class<?> status = findClass(
                    "android.credentials.selection.IntentCreationResult$OemUiUsageStatus", cl);
            callMethod(builder, "setOemUiUsageStatus", findField(status, "SUCCESS").get(null));
            return cn;
        } catch (Throwable t) {
            warn("system: OEM chooser override failed", t);
            return null;
        }
    }

    static boolean isUsable(Context ctx, ComponentName cn) {
        try {
            PackageManager pm = ctx.getPackageManager();
            ActivityInfo ai = pm.getActivityInfo(cn, PackageManager.MATCH_SYSTEM_ONLY);
            int state = pm.getComponentEnabledSetting(cn);
            boolean enabled = state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    || (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && ai.enabled);
            return enabled && ai.exported;
        } catch (Throwable t) {
            return false;
        }
    }

    // ---------------------------------------------------------------- Settings

    static final ReentrantLock SPOOF_LOCK = new ReentrantLock(true);
    static final ThreadLocal<int[]> SPOOF_DEPTH = new ThreadLocal<int[]>() {
        @Override
        protected int[] initialValue() {
            return new int[1];
        }
    };
    static Field sIntlField;
    static boolean sIntlOriginal;
    static Object sUnsafe;
    static Method sPutBoolean;
    static long sIntlOffset;

    static void setIntl(boolean value) throws ReflectiveOperationException {
        sPutBoolean.invoke(sUnsafe, sIntlField.getDeclaringClass(), sIntlOffset, value);
    }

    /** Temporarily reports miui.os.Build.IS_INTERNATIONAL_BUILD = true while the hooked method runs. */
    private final Hooker intlSpoof = chain -> {
        if (!on(Prefs.SETTINGS_PROVIDERS)) return chain.proceed();
        SPOOF_LOCK.lock();
        int[] depth = SPOOF_DEPTH.get();
        try {
            if (depth[0]++ == 0) {
                try {
                    setIntl(true);
                } catch (Throwable t) {
                    warn("settings: spoof failed", t);
                }
            }
            return chain.proceed();
        } finally {
            try {
                if (--depth[0] == 0) setIntl(sIntlOriginal);
            } catch (Throwable t) {
                warn("settings: restore failed", t);
            } finally {
                SPOOF_LOCK.unlock();
            }
        }
    };

    private void hookSettings(ClassLoader cl) {
        try {
            sIntlField = findField(findClass("miui.os.Build", cl), "IS_INTERNATIONAL_BUILD");
            // ART refuses Field.set on static final fields: write the static slot with Unsafe instead.
            Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
            sUnsafe = findField(unsafeClass, "theUnsafe").get(null);
            sPutBoolean = unsafeClass.getMethod("putBoolean", Object.class, long.class, boolean.class);
            sIntlOffset = findField(Field.class, "offset").getInt(sIntlField);
            sIntlOriginal = sIntlField.getBoolean(null);
            log("settings: IS_INTERNATIONAL_BUILD=" + sIntlOriginal + " offset=" + sIntlOffset);
        } catch (Throwable t) {
            warn("settings: miui.os.Build.IS_INTERNATIONAL_BUILD not found", t);
            return;
        }
        String base = "com.android.settings.applications.credentials.";
        // Provider list: CN build filters to Xiaomi's whitelist.
        hookAll(cl, base + "DefaultCombinedPreferenceController", "getCombinedProviderInfos");
        // Picking a provider: CN build replaces the choice with Xiaomi's provider.
        hookAll(cl, base + "DefaultCombinedPicker", "setDefaultKey");
        // Gear / left side of a provider row: CN build refuses to open the provider's settings.
        try {
            Class<?> listener = findClass(
                    base + "CredentialManagerPreferenceController$CombiPreference$OnCombiPreferenceClickListener", cl);
            int n = 0;
            for (int i = 1; i < 30; i++) {
                Class<?> c = findClassIfExists(base + "CredentialManagerPreferenceController$" + i, cl);
                if (c == null || !listener.isAssignableFrom(c)) continue;
                for (Method m : c.getDeclaredMethods()) {
                    if (m.getName().equals("onLeftSideClicked")) {
                        hook(m).intercept(intlSpoof);
                        n++;
                    }
                }
            }
            log("settings: onLeftSideClicked hooks=" + n);
        } catch (Throwable t) {
            warn("settings: onLeftSideClicked hook failed", t);
        }
    }

    private void hookAll(ClassLoader cl, String cls, String method) {
        try {
            int n = hookAllMethods(findClass(cls, cl), method, intlSpoof);
            log("settings: " + cls.substring(cls.lastIndexOf('.') + 1) + "." + method + " hooks=" + n);
        } catch (Throwable t) {
            warn("settings: hook " + cls + "." + method + " failed", t);
        }
    }

    // ---------------------------------------------------------------- Security Center

    private void hookSecurityCenter() {
        Hooker guard = chain -> {
            List<Object> args = chain.getArgs();
            if (args.size() < 3 || !PROVIDER_KEYS.contains(String.valueOf(args.get(1)))
                    || !on(Prefs.BLOCK_SC_RESET)) return chain.proceed();
            log("securitycenter: blocked " + args.get(1) + "=" + args.get(2));
            return Boolean.TRUE;
        };
        try {
            Class<?> secure = android.provider.Settings.Secure.class;
            int n = hookAllMethods(secure, "putString", guard)
                    + hookAllMethods(secure, "putStringForUser", guard);
            log("securitycenter: provider reset guard hooks=" + n);
        } catch (Throwable t) {
            warn("securitycenter: hook failed", t);
        }
    }

    // ---------------------------------------------------------------- SettingsProvider (system_server)

    /** Let the module UI read the hidden credential_service* keys to show the current provider. */
    private void hookSettingsProvider(ClassLoader cl) {
        Class<?> provider = findClassIfExists("com.android.providers.settings.SettingsProvider", cl);
        if (provider == null) {
            log("settingsprovider: class not found");
            return;
        }
        // enforceSettingReadable is private and gets inlined into its AOT-compiled callers, so hooking
        // it has no effect. Instead, run HyperNative's own GET_secure calls for these keys as system.
        int n = hookAllMethods(provider, "call", chain -> {
            List<Object> args = chain.getArgs();
            if (args.size() == 3 && "GET_secure".equals(args.get(0))
                    && HOOK_PRINT_KEY.equals(args.get(1)) && isSelf(chain.getThisObject())) {
                Bundle reply = new Bundle();
                reply.putString("value", HOOK_PRINT);
                return reply;
            }
            if (args.size() != 3 || !"GET_secure".equals(args.get(0))
                    || !PROVIDER_KEYS.contains(String.valueOf(args.get(1)))
                    || !isSelf(chain.getThisObject())) return chain.proceed();
            long token = Binder.clearCallingIdentity();
            try {
                return chain.proceed();
            } finally {
                Binder.restoreCallingIdentity(token);
            }
        });
        log("settingsprovider: readable hook=" + n);
    }

    private static boolean isSelf(Object provider) {
        try {
            return SELF.equals(((ContentProvider) provider).getCallingPackage());
        } catch (Throwable t) {
            return false;
        }
    }

    // ---------------------------------------------------------------- Scanner

    private void hookScanner(ClassLoader cl) {
        Class<?> bean = findClassIfExists("com.xiaomi.scanner.module.code.utils.bean.MiFiDoBean", cl);
        if (bean == null) {
            log("scanner: MiFiDoBean not found");
            return;
        }
        int n = hookAllMethods(bean, "getAppPackageName",
                chain -> on(Prefs.SCANNER_FIDO) ? "" : chain.proceed());
        log("scanner: FIDO hooks=" + n);
    }
}
