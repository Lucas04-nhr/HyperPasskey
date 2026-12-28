// Based on MainActivity.java of HyperNative by freefrank (https://github.com/freefrank/hypernative), which has no license.
// Modified by Lucas04-nhr, 2026. Changes licensed under GPL-3.0-or-later.

package top.lucas04.hyperpasskey;

import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.drawable.Icon;
import android.os.Bundle;
import android.widget.Toast;
import io.github.local.esimh4ui.ThemedActivity;
import io.github.local.esimh4ui.UiKit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Logic of the main screen; its Compose pages are in {@code MainScreen.kt}. */
public final class MainActivity extends ThemedActivity {
    static final int PAGE_HOME = 0;
    static final int PAGE_SETTINGS = 1;
    private static final String STATE_PAGE = "page";

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    /** Run on the UI thread after the next status has been read. */
    private final List<Runnable> refreshDone = new ArrayList<>();
    /** Only the newest read may write its result. */
    private int refreshId;
    private final Runnable connectionListener = () -> runOnUiThread(() -> {
        if (isDestroyed()) return;
        readSwitches();
        refresh(null);
    });
    private App app;
    private MainUiState state;
    private Toast toast;
    private final HiddenEntryGesture troubleshootGesture = new HiddenEntryGesture();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        app = (App) getApplication();
        if (!Onboarding.isAccepted(this)) {
            // Finishing here skips onResume, so nothing connects to the network before the user agreed
            startActivity(new Intent(this, OnboardingActivity.class));
            finish();
            return;
        }
        LaunchAnimation launchAnimation = LaunchAnimation.install(this);
        refreshDone.add(launchAnimation::markReady);
        // Do not keep the splash screen if the framework or the settings provider is slow to answer
        getWindow().getDecorView().postDelayed(launchAnimation::markReady, 1000);
        state = new MainUiState(savedInstanceState != null
                ? savedInstanceState.getInt(STATE_PAGE, PAGE_HOME) : PAGE_HOME);
        UiKit.applyEdgeToEdge(this, palette);
        MainScreen.setMainContent(this, state);
        app.setListener(connectionListener);
        readSwitches();
        if (savedInstanceState == null && "test_picker".equals(getIntent().getStringExtra("action"))) testPicker();
    }

    @Override
    protected void onResume() {
        super.onResume();
        UpdateChecker.checkOnLaunch(this);
        if (isThemeRecreating()) return;
        refresh(null);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_PAGE, state.getCurrentPage());
    }

    @Override
    protected void onDestroy() {
        app.removeListener(connectionListener);
        worker.shutdown();
        super.onDestroy();
    }

    // --- for the Compose screen (MainScreen.kt) -------------------------------------------------

    /** The theme colors (the field is protected). */
    UiKit.Palette paletteColors() {
        return palette;
    }

    /** Reads the status again; {@code done} (may be null) runs on the UI thread afterwards. */
    void refresh(Runnable done) {
        if (done != null) refreshDone.add(done);
        int id = ++refreshId;
        state.setBusy(true);
        worker.execute(() -> {
            ModuleStatus status = ModuleStatus.read(app);
            runOnUiThread(() -> {
                // A newer read is on its way and will run the callbacks
                if (id != refreshId || isDestroyed()) return;
                state.setStatus(status);
                state.setBusy(false);
                List<Runnable> callbacks = new ArrayList<>(refreshDone);
                refreshDone.clear();
                callbacks.forEach(Runnable::run);
            });
        });
    }

    /** Shows the stored values. The switches stay disabled until the framework is connected. */
    private void readSwitches() {
        SharedPreferences prefs = app.prefs();
        if (prefs != null) Onboarding.restoreFeatures(this, prefs);
        state.setConnected(prefs != null);
        for (String key : Prefs.ALL) {
            state.getSwitches().put(key, prefs == null || prefs.getBoolean(key, true));
        }
    }

    void setSwitch(String key, boolean on) {
        SharedPreferences prefs = app.prefs();
        if (prefs == null) return;
        prefs.edit().putBoolean(key, on).apply();
        state.getSwitches().put(key, on);
    }

    /** Seven taps on the status card open the troubleshooting page. */
    void onStatusTap() {
        if (troubleshootGesture.tap(this, R.string.troubleshoot_taps_remaining, R.string.troubleshoot_opened)) {
            startActivity(new Intent(this, TroubleshootActivity.class));
        }
    }

    void openSystemStatus() {
        startActivity(new Intent(this, SystemStatusActivity.class));
    }

    void openPasswords() {
        PasswordsActivity.open(this);
    }

    void openPreferredProvider() {
        worker.execute(() -> {
            ComponentName provider = SystemInfo.preferredProvider(this);
            Intent launch = provider == null ? null
                    : getPackageManager().getLaunchIntentForPackage(provider.getPackageName());
            runOnUiThread(() -> {
                if (launch == null) showToast(getString(R.string.preferred_none));
                else startActivity(launch);
            });
        });
    }

    void pinPasswordsShortcut() {
        ShortcutManager shortcuts = getSystemService(ShortcutManager.class);
        if (shortcuts == null || !shortcuts.isRequestPinShortcutSupported()) {
            showToast(getString(R.string.pin_unsupported));
            return;
        }
        shortcuts.requestPinShortcut(new ShortcutInfo.Builder(this, "passwords_pinned")
                .setShortLabel(getString(R.string.passwords_short))
                .setLongLabel(getString(R.string.passwords_long))
                .setIcon(Icon.createWithResource(this, R.mipmap.ic_passwords))
                .setIntent(new Intent(Intent.ACTION_VIEW).setClass(this, PasswordsActivity.class))
                .build(), ShortcutPinnedReceiver.callback(this));
    }

    void testPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        try {
            startActivityForResult(intent, 1);
        } catch (RuntimeException e) {
            showToast(getString(R.string.picker_failed, e.getMessage()));
        }
    }

    /** Restarts the hooked apps. The hooks in system_server need {@link #askSoftReboot()}. */
    void restartApps() {
        runAsRoot("am force-stop com.android.settings; am force-stop com.miui.securitycenter;"
                + " am force-stop com.xiaomi.scanner", R.string.restart_apps_done, R.string.restart_apps_failed);
    }

    void askSoftReboot() {
        UiKit.showDialog(this, palette, getString(R.string.soft_reboot), getString(R.string.soft_reboot_message),
                false, getString(R.string.soft_reboot), () -> {
                    showToast(getString(R.string.soft_reboot_running));
                    // On its own thread: it waits for the system to go down
                    new Thread(() -> {
                        if (RootShell.softReboot().status == RootShell.Status.OK) return;
                        runOnUiThread(() -> showToast(getString(R.string.soft_reboot_failed)));
                    }, "HyperPasskey-Reboot").start();
                }, getString(android.R.string.cancel));
    }

    private void runAsRoot(String command, int done, int failed) {
        worker.execute(() -> {
            boolean ok = RootShell.run(command).status == RootShell.Status.OK;
            runOnUiThread(() -> showToast(getString(ok ? done : failed)));
        });
    }

    void showToast(String text) {
        if (toast != null) toast.cancel();
        toast = Toast.makeText(this, text, Toast.LENGTH_SHORT);
        toast.show();
    }
}
