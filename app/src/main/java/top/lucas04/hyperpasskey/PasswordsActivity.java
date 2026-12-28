// Based on PasswordsActivity.java of HyperNative by freefrank (https://github.com/freefrank/hypernative), which has no license.
// Modified by Lucas04-nhr, 2026. Changes licensed under AGPL-3.0-or-later.

package top.lucas04.hyperpasskey;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

/**
 * Launcher entry for the AOSP "Passwords, passkeys & accounts" page, which HyperOS CN
 * keeps in Settings but never links to.
 */
public final class PasswordsActivity extends Activity {
    private static final ComponentName ACCOUNTS = new ComponentName(
            "com.android.settings", "com.android.settings.Settings$AccountDashboardActivity");

    static void open(Context ctx) {
        Intent intent = new Intent().setComponent(ACCOUNTS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            ctx.startActivity(intent);
        } catch (RuntimeException e) {
            Toast.makeText(ctx, ctx.getString(R.string.passwords_failed, e.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        open(this);
        finish();
    }
}
