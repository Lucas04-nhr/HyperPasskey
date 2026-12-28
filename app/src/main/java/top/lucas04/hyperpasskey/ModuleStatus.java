// Based on MainActivity.java of HyperNative by freefrank (https://github.com/freefrank/hypernative), which has no license.
// Modified by Lucas04-nhr, 2026. Changes licensed under GPL-3.0-or-later.

package top.lucas04.hyperpasskey;

import android.content.Context;
import io.github.libxposed.service.HookedTarget;
import io.github.libxposed.service.XposedService;

/** What the home page shows about the module, read off the main thread. */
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

    final Hooks hooks;
    /** Name and version of the Xposed framework, or null. */
    final String framework;

    private ModuleStatus(Context ctx, XposedService service) {
        hooks = service == null ? Hooks.INACTIVE : hooks(ctx, service);
        framework = service == null ? null : framework(service);
    }

    /** Waits shortly for the framework, so call it off the main thread. */
    static ModuleStatus read(App app) {
        return new ModuleStatus(app, app.awaitService());
    }

    /**
     * Compares the hooks in system_server with those of this app by their fingerprint, so that an
     * update that only changes the UI does not ask for a restart.
     */
    private static Hooks hooks(Context ctx, XposedService service) {
        String running = null;
        try {
            running = SystemInfo.queryProvider(ctx, Hook.HOOK_PRINT_KEY);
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
}
