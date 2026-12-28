// Based on MainActivity.java of HyperNative by freefrank (https://github.com/freefrank/hypernative), which has no license.
// Modified by Lucas04-nhr, 2026. Changes licensed under AGPL-3.0-or-later.

package top.lucas04.hyperpasskey;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import io.github.libxposed.service.HookedTarget;
import io.github.libxposed.service.XposedService;

/** What the home page shows about the module and the system, read off the main thread. */
public final class ModuleStatus {
    /** The hooks in system_server, which only a restart of Android loads again. */
    public enum Hooks {
        /** The framework is not connected: the module is not enabled. */
        INACTIVE,
        /** The same code as in this version of the app, so no restart is needed. */
        CURRENT,
        /** From another version of the app with different hooks. */
        OUTDATED,
        /** Not loaded because the user turned off the system framework in the module scope. */
        NOT_IN_SCOPE,
        /** No answer: the hooks are not loaded yet, or are from a version that does not report them. */
        NOT_LOADED
    }

    private static final String PRIMARY = "credential_service_primary";
    private static final String AUTOFILL = "autofill_service";

    final Hooks hooks;
    /** Name and version of the Xposed framework, or null. */
    final String framework;
    final String passkeyProvider;
    final String autofillProvider;
    final boolean fileManagerInstalled;

    private ModuleStatus(Context ctx, XposedService service) {
        hooks = service == null ? Hooks.INACTIVE : hooks(ctx, service);
        framework = service == null ? null : framework(service);
        passkeyProvider = label(ctx, secure(ctx, PRIMARY));
        autofillProvider = label(ctx, secure(ctx, AUTOFILL));
        fileManagerInstalled = installed(ctx, "com.android.fileexplorer");
    }

    /** Blocks: it may ask for root, see {@link #secure}. */
    static ModuleStatus read(App app, Context ctx) {
        return new ModuleStatus(ctx, app.service());
    }

    /**
     * Compares the hooks in system_server with those of this app by their fingerprint, so that an
     * update that only changes the UI does not ask for a restart.
     */
    private static Hooks hooks(Context ctx, XposedService service) {
        String running = null;
        try {
            running = provider(ctx, Hook.HOOK_PRINT_KEY);
        } catch (RuntimeException ignored) {
            // Without the hook, the provider refuses the unknown key
        }
        if (Hook.HOOK_PRINT.equals(running)) return Hooks.CURRENT;
        if (running != null && !running.isEmpty()) return Hooks.OUTDATED;
        if (isCurrentInSystemServer(service)) return Hooks.CURRENT;
        return isSystemInScope(service) ? Hooks.NOT_LOADED : Hooks.NOT_IN_SCOPE;
    }

    /** Whether a restart can load the hooks in system_server. True when the framework does not tell. */
    private static boolean isSystemInScope(XposedService service) {
        try {
            return service.getScope().contains("system");
        } catch (RuntimeException e) {
            return true;
        }
    }

    /**
     * What the framework knows (API 102), in case the hook that answers with the fingerprint does not
     * work on this system. The framework compares whole APKs, so it cannot replace the fingerprint.
     */
    private static boolean isCurrentInSystemServer(XposedService service) {
        try {
            for (HookedTarget target : service.getRunningTargets()) {
                // Settings runs with the system uid too
                if (target.getUid() == android.os.Process.SYSTEM_UID
                        && target.getProcessName().startsWith("system")
                        && target.getState() == HookedTarget.State.UP_TO_DATE) {
                    return true;
                }
            }
        } catch (RuntimeException ignored) {
            // API 101, or the framework went away
        }
        return false;
    }

    private static String framework(XposedService service) {
        try {
            return service.getFrameworkName() + " " + service.getFrameworkVersion();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The app to open for "preferred password manager", or null. */
    static ComponentName preferredProvider(Context ctx) {
        String flat = secure(ctx, PRIMARY);
        if (flat == null || flat.isEmpty()) flat = secure(ctx, AUTOFILL);
        return flat == null ? null : ComponentName.unflattenFromString(flat.split(":")[0]);
    }

    /** Asks the settings provider directly, without the checks of {@link Settings.Secure}. */
    private static String provider(Context ctx, String key) {
        Bundle reply = ctx.getContentResolver().call(Settings.Secure.CONTENT_URI, "GET_secure", key, null);
        return reply == null ? null : reply.getString("value");
    }

    /** A secure setting: empty when it is not set, null when it cannot be read. */
    private static String secure(Context ctx, String key) {
        // Hidden keys (credential_service*) are unreadable for apps since Android 12; the module's
        // SettingsProvider hook lets this app read them (active after a restart). Root is a fallback.
        try {
            String value = Settings.Secure.getString(ctx.getContentResolver(), key);
            if (value != null && !value.isEmpty()) return value;
        } catch (SecurityException ignored) {
        }
        try {
            // Settings.Secure.getString refuses hidden keys client-side before asking the provider,
            // so call the provider directly; the SettingsProvider hook answers for this app only.
            String value = provider(ctx, key);
            return value == null ? "" : value;
        } catch (RuntimeException ignored) {
        }
        RootShell.Result result = RootShell.run("settings get secure " + key);
        if (result.status != RootShell.Status.OK) return null;
        String value = result.output.trim();
        return value.equals("null") ? "" : value;
    }

    private static String label(Context ctx, String flat) {
        if (flat == null) return ctx.getString(R.string.provider_unreadable);
        if (flat.isEmpty()) return ctx.getString(R.string.provider_none);
        ComponentName component = ComponentName.unflattenFromString(flat.split(":")[0]);
        if (component == null) return flat;
        String name = component.getPackageName();
        try {
            PackageManager pm = ctx.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(name, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return ctx.getString(R.string.provider_missing, name);
        }
    }

    private static boolean installed(Context ctx, String name) {
        try {
            ctx.getPackageManager().getApplicationInfo(name, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }
}
