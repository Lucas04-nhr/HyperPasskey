// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Lucas04-nhr
// Adapted from Onboarding.java of Hyper eSIM.

package top.lucas04.hyperpasskey;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import top.lucas04.hyperpasskey.InfoPageActivity.Section;

/**
 * The first-run pages: what they say and whether the user agreed to the legal and privacy
 * statement. {@link MainActivity} opens {@link OnboardingActivity} until then, so the app makes no
 * network request before. The hooks do not check the agreement; withdrawing it turns their
 * switches off.
 */
final class Onboarding {
    /** The wizard's start page. */
    static final int STEP_START = 0;
    static final int STEP_WELCOME = 1;
    static final int STEP_LEGAL = 2;
    static final int STEP_SETUP = 3;
    /** The wizard's finish page. */
    static final int STEP_DONE = 4;

    /** Raise it when the statement changes in a way users have to agree to again. */
    private static final int STATEMENT_VERSION = 1;
    private static final String TAG = "HyperPasskey";
    private static final String PREFS = "onboarding";
    private static final String KEY_ACCEPTED_VERSION = "accepted_statement_version";
    /** The features that were off already when the agreement was withdrawn; absent otherwise. */
    private static final String KEY_SWITCHES_OFF = "switches_off_before_withdrawal";

    private Onboarding() {}

    static boolean isAccepted(Context context) {
        return prefs(context).getInt(KEY_ACCEPTED_VERSION, 0) >= STATEMENT_VERSION;
    }

    static void accept(Context context) {
        prefs(context).edit().putInt(KEY_ACCEPTED_VERSION, STATEMENT_VERSION).apply();
    }

    /**
     * Withdraws the agreement, turns all features off and closes the app; the next start shows the
     * first-run pages again. The hooks read the switches on every call, so this needs neither root
     * nor a restart. A message says when the features could not be turned off.
     */
    static void withdraw(Activity activity) {
        App app = (App) activity.getApplication();
        UpdateChecker.cancelDownload(activity);
        new Thread(() -> {
            prefs(app).edit().remove(KEY_ACCEPTED_VERSION).commit();
            boolean off = turnOffFeatures(app);
            new Handler(Looper.getMainLooper()).post(() -> {
                Toast.makeText(app, off ? R.string.consent_withdrawn : R.string.consent_withdrawn_hooks_on,
                        Toast.LENGTH_LONG).show();
                for (ActivityManager.AppTask task : app.getSystemService(ActivityManager.class).getAppTasks()) {
                    task.finishAndRemoveTask();
                }
            });
        }, "HyperPasskey-Withdraw").start();
    }

    /** Blocks. Returns false when hooks may still be active. */
    private static boolean turnOffFeatures(App app) {
        app.awaitService();
        SharedPreferences switches = app.prefs();
        // Without the framework the switches cannot be changed, but usually no hook is loaded either
        if (switches == null) return !areHooksRunning(app);
        try {
            SharedPreferences own = prefs(app);
            // Still there when the app could not restore the switches since the last withdrawal
            if (!own.contains(KEY_SWITCHES_OFF)) {
                Set<String> off = new HashSet<>();
                for (String key : Prefs.ALL) {
                    if (!switches.getBoolean(key, true)) off.add(key);
                }
                own.edit().putStringSet(KEY_SWITCHES_OFF, off).commit();
            }
            SharedPreferences.Editor editor = switches.edit();
            for (String key : Prefs.ALL) editor.putBoolean(key, false);
            return editor.commit();
        } catch (RuntimeException e) {
            Log.w(TAG, "could not turn the features off", e);
            return false;
        }
    }

    /** The module can be disabled in the framework while system_server still runs its hooks. */
    private static boolean areHooksRunning(Context context) {
        try {
            String print = SystemInfo.queryProvider(context, Hook.HOOK_PRINT_KEY);
            return print != null && !print.isEmpty();
        } catch (RuntimeException e) {
            // Without the hook, the provider refuses the unknown key
            return false;
        }
    }

    /**
     * Brings the switches back to what they were before the agreement was withdrawn, once the user
     * has agreed again. {@code switches} are the preferences shared with the hooks.
     */
    static void restoreFeatures(Context context, SharedPreferences switches) {
        SharedPreferences own = prefs(context);
        if (!own.contains(KEY_SWITCHES_OFF) || !isAccepted(context)) return;
        Set<String> off = own.getStringSet(KEY_SWITCHES_OFF, Set.of());
        SharedPreferences.Editor editor = switches.edit();
        for (String key : Prefs.ALL) editor.putBoolean(key, !off.contains(key));
        try {
            if (editor.commit()) own.edit().remove(KEY_SWITCHES_OFF).apply();
        } catch (RuntimeException e) {
            Log.w(TAG, "could not restore the features", e);
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static String title(Context context, int step) {
        return context.getString(step == STEP_LEGAL ? R.string.legal_title
                : step == STEP_SETUP ? R.string.onboarding_setup_title : R.string.onboarding_welcome_title);
    }

    /** The cards of the welcome and setup steps. */
    static List<Section> sections(Context context, int step) {
        if (step == STEP_SETUP) {
            return List.of(
                    section(context, R.string.onboarding_scope_title, R.string.onboarding_scope_text),
                    section(context, R.string.onboarding_restart_title, R.string.onboarding_restart_text),
                    section(context, R.string.onboarding_provider_title, R.string.onboarding_provider_text));
        }
        return List.of(
                section(context, R.string.onboarding_about_title, R.string.onboarding_about_text),
                section(context, R.string.onboarding_need_title, R.string.onboarding_need_text),
                section(context, R.string.onboarding_original_title, R.string.onboarding_original_text));
    }

    /** The legal and privacy statement; the About page shows it too ({@link LegalActivity}). */
    static List<Section> legal(Context context) {
        return List.of(
                section(context, R.string.legal_independent_title, R.string.legal_independent_text),
                section(context, R.string.legal_risk_title, R.string.legal_risk_text),
                section(context, R.string.legal_services_title, R.string.legal_services_text),
                section(context, R.string.legal_license_title, R.string.legal_license_text),
                section(context, R.string.privacy_device_title, R.string.privacy_device_text),
                section(context, R.string.privacy_network_title, R.string.privacy_network_text),
                section(context, R.string.privacy_permissions_title, R.string.privacy_permissions_text),
                section(context, R.string.privacy_contact_title, R.string.privacy_contact_text));
    }

    private static Section section(Context context, int title, int text) {
        return new Section(context.getString(title)).note(context.getString(text));
    }
}
