// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Lucas04-nhr
// Adapted from TroubleshootActivity.java of Hyper eSIM.

package top.lucas04.hyperpasskey;

import android.content.SharedPreferences;
import android.os.Bundle;
import io.github.libxposed.service.XposedService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import top.lucas04.hyperpasskey.Troubleshooting.State;
import top.lucas04.hyperpasskey.Troubleshooting.Step;

/**
 * Checks everything the module depends on in order and says how to fix the first problem. It also lists
 * the hooks that no longer fit the ROM.
 */
public final class TroubleshootActivity extends InfoPageActivity {
    private static final String GMS = "com.google.android.gms";
    private static final String HOOK_LOG = "logcat -b all -d -v threadtime -s " + Hook.TAG;
    /** The feature switches that need an app in the scope, and that app. */
    private static final String[][] HOOKED_APPS = {
            {Prefs.SETTINGS_PROVIDERS, "com.android.settings"},
            {Prefs.BLOCK_SC_RESET, "com.miui.securitycenter"},
            {Prefs.SCANNER_FIDO, "com.xiaomi.scanner"},
    };

    private final LogExport logExport = new LogExport(this);
    /** Guards against parallel root checks; touched on the UI thread only. */
    private boolean readingLog;
    /** The log lines of the hooks; null until they were read with root. */
    private volatile String hookLog;

    @Override
    String pageTitle() {
        return getString(R.string.row_troubleshoot);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        readLog();
    }

    @Override
    void refresh(boolean pulled) {
        super.refresh(pulled);
        // Not on every resume: a root prompt pauses the page, so a refusal would ask again at once.
        if (pulled) readLog();
    }

    /** Blocks: reads the framework, the switches and the system settings. */
    static Troubleshooting.Facts facts(App app) {
        ModuleStatus status = ModuleStatus.read(app);
        Troubleshooting.Facts facts = new Troubleshooting.Facts();
        facts.moduleActive = status.hooks != ModuleStatus.Hooks.INACTIVE;
        facts.systemInScope = facts.moduleActive && status.hooks != ModuleStatus.Hooks.NOT_IN_SCOPE;
        facts.systemHooksCurrent = status.hooks == ModuleStatus.Hooks.CURRENT;
        List<String> missing = appsMissingInScope(app);
        facts.appsInScope = missing == null ? null : missing.isEmpty();
        facts.needsGoogle = isOn(app, Prefs.GMS_CHOOSER) || isOn(app, Prefs.GMS_HYBRID);
        facts.googleEnabled = SystemInfo.isEnabled(app, GMS);
        facts.needsProvider = isOn(app, Prefs.SETTINGS_PROVIDERS);
        String provider = SystemInfo.passkeyProvider(app);
        facts.providerSet = provider == null ? null
                : !provider.isEmpty() && SystemInfo.isInstalled(app, provider.split("[/:]")[0]);
        return facts;
    }

    /** Installed apps whose feature is on, but which are not in the scope; null when it is unknown. */
    private static List<String> appsMissingInScope(App app) {
        XposedService service = app.service();
        if (service == null) return null;
        List<String> scope;
        try {
            scope = service.getScope();
        } catch (RuntimeException e) {
            return null;
        }
        List<String> missing = new ArrayList<>();
        for (String[] hooked : HOOKED_APPS) {
            if (isOn(app, hooked[0]) && !scope.contains(hooked[1]) && SystemInfo.isInstalled(app, hooked[1])) {
                missing.add(hooked[1]);
            }
        }
        return missing;
    }

    private static boolean isOn(App app, String key) {
        SharedPreferences prefs = app.prefs();
        return prefs == null || prefs.getBoolean(key, true);
    }

    @Override
    List<Section> load() {
        Map<Step, State> states = Troubleshooting.evaluate(facts((App) getApplication()));
        List<Section> out = new ArrayList<>();
        out.add(new Section(getString(R.string.ts_section_next))
                .note(getString(remedy(Troubleshooting.nextProblem(states))))
                .primaryAction(getString(R.string.ts_export_logs), logExport::export));

        Section steps = new Section(getString(R.string.ts_section_steps));
        for (Map.Entry<Step, State> entry : states.entrySet()) {
            State state = entry.getValue();
            steps.line(getString(stepName(entry.getKey())), getString(stateName(state)),
                    state == State.OK ? Boolean.TRUE : state == State.FAILED ? Boolean.FALSE : null, false);
        }
        out.add(steps);
        out.add(hooks());
        return out;
    }

    private Section hooks() {
        Section section = new Section(getString(R.string.ts_section_hooks));
        String log = hookLog;
        if (log == null) return section.note(getString(R.string.ts_hooks_need_root));
        Map<HookLog.Process, List<HookLog.Result>> found = HookLog.parse(log);
        boolean failed = false;
        for (HookLog.Process process : HookLog.Process.values()) {
            failed |= addHooks(section, getString(processName(process)), found.get(process));
        }
        return section.note(getString(failed ? R.string.ts_hooks_note : R.string.ts_hooks_source));
    }

    /** Adds how many hooks of a process are installed and one line per failure. */
    private boolean addHooks(Section section, String process, List<HookLog.Result> results) {
        if (results == null) {
            section.line(process, getString(R.string.ts_hooks_unknown), null, false);
            return false;
        }
        List<Line> failures = new ArrayList<>();
        for (HookLog.Result result : results) {
            if (!result.error.isEmpty()) failures.add(new Line(result.name, result.error, false, true));
        }
        section.line(process, getString(R.string.ts_hooks_count, results.size() - failures.size(), results.size()),
                failures.isEmpty(), false);
        section.lines.addAll(failures);
        return !failures.isEmpty();
    }

    /** Reads the log with root in the background, then updates the page. */
    private void readLog() {
        if (readingLog) return;
        readingLog = true;
        runInBackground(() -> {
            RootShell.Result result = RootShell.run(HOOK_LOG);
            boolean read = result.status == RootShell.Status.OK;
            hookLog = read ? result.output : null;
            runOnUiThread(() -> {
                readingLog = false;
                if (isFinishing() || isDestroyed()) return;
                if (!read) {
                    toast(result.status == RootShell.Status.TIMEOUT ? R.string.ts_root_timeout : R.string.ts_root_failed);
                }
                refresh(false);
            });
        });
    }

    private static int remedy(Step step) {
        if (step == null) return R.string.ts_all_ok;
        switch (step) {
            case MODULE:
                return R.string.ts_fix_module;
            case SYSTEM_SCOPE:
                return R.string.status_not_in_scope_text;
            case SYSTEM_HOOKS:
                return R.string.ts_fix_hooks;
            case APP_SCOPE:
                return R.string.ts_fix_app_scope;
            case GOOGLE_SERVICES:
                return R.string.ts_fix_google;
            default:
                return R.string.ts_fix_provider;
        }
    }

    private static int stepName(Step step) {
        switch (step) {
            case MODULE:
                return R.string.ts_step_module;
            case SYSTEM_SCOPE:
                return R.string.ts_step_system_scope;
            case SYSTEM_HOOKS:
                return R.string.info_hooks;
            case APP_SCOPE:
                return R.string.ts_step_app_scope;
            case GOOGLE_SERVICES:
                return R.string.ts_step_google;
            default:
                return R.string.info_passkey;
        }
    }

    private static int stateName(State state) {
        switch (state) {
            case OK:
                return R.string.ts_ok;
            case FAILED:
                return R.string.ts_failed;
            case UNKNOWN:
                return R.string.ts_unknown;
            default:
                return R.string.ts_blocked;
        }
    }

    private static int processName(HookLog.Process process) {
        switch (process) {
            case SYSTEM:
                return R.string.ts_process_system;
            case SETTINGS:
                return R.string.ts_process_settings;
            case SECURITY_CENTER:
                return R.string.ts_process_security;
            default:
                return R.string.ts_process_scanner;
        }
    }
}
