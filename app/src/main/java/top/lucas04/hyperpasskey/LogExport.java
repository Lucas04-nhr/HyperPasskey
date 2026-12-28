// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Lucas04-nhr
// Adapted from AboutLogExport.java of Hyper eSIM.

package top.lucas04.hyperpasskey;

import android.app.Activity;
import android.content.Context;
import android.util.Log;
import android.widget.Toast;

/** Exports the module logs: the hidden gesture of the About page and the troubleshooting page. */
final class LogExport {
    private final Activity activity;
    private final HiddenEntryGesture gesture = new HiddenEntryGesture();
    private boolean exporting;

    LogExport(Activity activity) {
        this.activity = activity;
    }

    void onHeaderTap() {
        if (exporting) return;
        if (gesture.tap(activity, R.string.export_taps_remaining, R.string.export_started)) run();
    }

    /** Exports at once and says where the file is. Call on the UI thread. */
    void export() {
        if (exporting) return;
        Toast.makeText(activity, R.string.export_started, Toast.LENGTH_SHORT).show();
        run();
    }

    private void run() {
        exporting = true;
        App app = (App) activity.getApplication();
        new Thread(() -> {
            String message;
            try {
                message = message(activity, ModuleLogExporter.export(app));
            } catch (Exception e) {
                Log.w("HyperPasskey", "could not export the logs", e);
                message = activity.getString(R.string.export_failed, e.getMessage());
            }
            String result = message;
            activity.runOnUiThread(() -> {
                exporting = false;
                Toast.makeText(app, result, Toast.LENGTH_LONG).show();
            });
        }, "HyperPasskey-LogExport").start();
    }

    private static String message(Context context, ModuleLogExporter.Export export) {
        return context.getString(export.hasModuleLog ? R.string.export_saved : R.string.export_saved_no_root,
                export.path);
    }
}
