// Based on App.java of HyperNative by freefrank (https://github.com/freefrank/hypernative), which has no license.
// Modified by Lucas04-nhr, 2026. Changes licensed under GPL-3.0-or-later.

package top.lucas04.hyperpasskey;

import android.app.Application;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.util.Log;
import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;

/** Holds the connection to the Xposed framework, which exists only while the module is enabled. */
public final class App extends Application implements XposedServiceHelper.OnServiceListener {
    /** The framework connects shortly after the process starts. Wait before calling the module inactive. */
    private static final long CONNECT_TIMEOUT_MS = 800;
    private final long created = SystemClock.uptimeMillis();
    private XposedService service;
    private SharedPreferences prefs;
    private Runnable listener;

    @Override
    public void onCreate() {
        super.onCreate();
        XposedServiceHelper.registerListener(this);
    }

    /** Null while the framework is not connected. */
    synchronized XposedService service() {
        return service;
    }

    /** The same, but gives the framework time to connect after the process has started. */
    XposedService awaitService() {
        long deadline = created + CONNECT_TIMEOUT_MS;
        while (service() == null && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(50);
        return service();
    }

    /** Preferences shared with the hooks, or null while the framework is not connected. */
    synchronized SharedPreferences prefs() {
        return prefs;
    }

    /** Called on a binder thread whenever {@link #prefs()} changes. */
    synchronized void setListener(Runnable r) {
        listener = r;
    }

    /** Does nothing if a newer activity has already installed its own listener. */
    synchronized void removeListener(Runnable r) {
        if (listener == r) listener = null;
    }

    @Override
    public void onServiceBind(XposedService s) {
        try {
            update(s, s.getRemotePreferences(Prefs.FILE));
        } catch (RuntimeException e) {
            Log.w(Hook.TAG, "remote preferences unavailable", e);
        }
    }

    @Override
    public void onServiceDied(XposedService s) {
        synchronized (this) {
            if (s != service) return;
        }
        update(null, null);
    }

    private void update(XposedService s, SharedPreferences p) {
        Runnable r;
        synchronized (this) {
            service = s;
            prefs = p;
            r = listener;
        }
        if (r != null) r.run();
    }
}
