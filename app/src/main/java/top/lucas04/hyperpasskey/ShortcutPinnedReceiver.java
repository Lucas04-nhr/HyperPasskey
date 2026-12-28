// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Lucas04-nhr

package top.lucas04.hyperpasskey;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentSender;
import android.widget.Toast;

/** Called by the system once the launcher has added the passwords shortcut; not when the user cancels. */
public final class ShortcutPinnedReceiver extends BroadcastReceiver {
    /** The callback for {@code ShortcutManager.requestPinShortcut}. */
    static IntentSender callback(Context context) {
        return PendingIntent.getBroadcast(context, 0, new Intent(context, ShortcutPinnedReceiver.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE).getIntentSender();
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        Toast.makeText(context.getApplicationContext(), R.string.pin_done, Toast.LENGTH_SHORT).show();
    }
}
