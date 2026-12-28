// Based on MainActivity.java of HyperNative by freefrank (https://github.com/freefrank/hypernative), which has no license.
// Modified by Lucas04-nhr, 2026. Changes licensed under GPL-3.0-or-later.

package top.lucas04.hyperpasskey;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;

/** Reads the credential providers and the installed apps. Call it off the main thread. */
final class SystemInfo {
    static final String FILE_MANAGER = "com.android.fileexplorer";
    private static final String PRIMARY = "credential_service_primary";
    private static final String AUTOFILL = "autofill_service";

    private SystemInfo() {}

    /** Flattened component: empty when none is set, null when it cannot be read. May ask for root. */
    static String passkeyProvider(Context ctx) {
        return secure(ctx, PRIMARY);
    }

    /** The same for autofill. */
    static String autofillProvider(Context ctx) {
        return secure(ctx, AUTOFILL);
    }

    /** The app to open for "preferred password manager", or null. */
    static ComponentName preferredProvider(Context ctx) {
        String flat = passkeyProvider(ctx);
        if (flat == null || flat.isEmpty()) flat = autofillProvider(ctx);
        return flat == null ? null : ComponentName.unflattenFromString(flat.split(":")[0]);
    }

    /** Asks the settings provider directly, without the checks of {@link Settings.Secure}. */
    static String queryProvider(Context ctx, String key) {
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
            String value = queryProvider(ctx, key);
            return value == null ? "" : value;
        } catch (RuntimeException ignored) {
        }
        RootShell.Result result = RootShell.run("settings get secure " + key);
        if (result.status != RootShell.Status.OK) return null;
        String value = result.output.trim();
        return value.equals("null") ? "" : value;
    }

    /** What to show for a provider returned by this class. */
    static String label(Context ctx, String flat) {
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

    static boolean isInstalled(Context ctx, String name) {
        return application(ctx, name) != null;
    }

    static boolean isEnabled(Context ctx, String name) {
        ApplicationInfo info = application(ctx, name);
        return info != null && info.enabled;
    }

    private static ApplicationInfo application(Context ctx, String name) {
        try {
            return ctx.getPackageManager().getApplicationInfo(name, 0);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }
}
