// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Lucas04-nhr

package top.lucas04.hyperpasskey;

import android.content.SharedPreferences;
import android.os.Build;
import io.github.libxposed.service.HookedTarget;
import io.github.libxposed.service.XposedService;
import java.util.Map;

/** The text file in a log export. It is in English, whatever the language of the app. */
final class DiagnosticReport {
    private DiagnosticReport() {}

    /** Blocks: the providers may be read with root. */
    static String create(App app) {
        StringBuilder out = new StringBuilder();
        AboutInfo about = AboutInfo.load(app);
        line(out, "App", about.versionText());
        line(out, "Commit", about.commit);
        line(out, "Hook fingerprint", Hook.HOOK_PRINT);
        line(out, "Device", Build.MANUFACTURER + " " + Build.MODEL + " (" + Build.DEVICE + ")");
        line(out, "Android", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        line(out, "Build", Build.DISPLAY);

        ModuleStatus status = ModuleStatus.read(app);
        line(out, "System hooks", status.hooks);
        line(out, "Framework", status.framework);
        XposedService service = app.service();
        if (service != null) {
            try {
                line(out, "Framework API", service.getApiVersion());
                line(out, "Scope", service.getScope());
                for (HookedTarget target : service.getRunningTargets()) {
                    line(out, "Hooked process", target.getProcessName() + " " + target.getState()
                            + " (" + target.getLoadedVersionCode() + ")");
                }
            } catch (RuntimeException e) {
                // API 101 does not list processes
                line(out, "Framework query", e);
            }
        }
        SharedPreferences prefs = app.prefs();
        for (String key : Prefs.ALL) {
            line(out, "Switch " + key, prefs == null ? "unavailable" : prefs.getBoolean(key, true));
        }
        line(out, "Passkey provider", SystemInfo.passkeyProvider(app));
        line(out, "Autofill provider", SystemInfo.autofillProvider(app));
        line(out, "Xiaomi File Manager installed", SystemInfo.isInstalled(app, SystemInfo.FILE_MANAGER));

        out.append("\nChecks\n");
        for (Map.Entry<Troubleshooting.Step, Troubleshooting.State> check
                : Troubleshooting.evaluate(TroubleshootActivity.facts(app)).entrySet()) {
            line(out, check.getKey().name(), check.getValue());
        }
        return out.toString();
    }

    private static void line(StringBuilder out, String label, Object value) {
        out.append(label).append(": ").append(value).append('\n');
    }
}
