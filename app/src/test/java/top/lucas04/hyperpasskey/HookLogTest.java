// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Lucas04-nhr

package top.lucas04.hyperpasskey;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.Test;
import top.lucas04.hyperpasskey.HookLog.Process;
import top.lucas04.hyperpasskey.HookLog.Result;

public class HookLogTest {
    private static String line(int pid, String message) {
        return "12-28 10:00:00.123  " + pid + "  1250 I HyperNative: " + message + "\n";
    }

    @Test
    public void readsInstalledHooks() {
        Map<Process, List<Result>> hooks = HookLog.parse("--------- beginning of system\n"
                + line(1234, "system_server: starting")
                + line(1234, "system: file picker hooks=1")
                + line(1234, "settingsprovider: readable hook=1")
                + line(2000, "settings: IS_INTERNATIONAL_BUILD=false offset=128")
                + line(2000, "settings: DefaultCombinedPicker.setDefaultKey hooks=0"));
        assertEquals(2, hooks.get(Process.SYSTEM).size());
        assertEquals("file picker", hooks.get(Process.SYSTEM).get(0).name);
        assertEquals("", hooks.get(Process.SYSTEM).get(1).error);
        // A hook that matched no method does nothing
        assertEquals("method not found", hooks.get(Process.SETTINGS).get(0).error);
        assertFalse(hooks.containsKey(Process.SCANNER));
    }

    @Test
    public void namesTheReasonOfAFailure() {
        List<Result> system = HookLog.parse(line(1234, "system: file picker hook failed")
                + line(1234, "java.lang.ClassNotFoundException: com.android.server.wm.Missing")
                + line(1234, "\tat java.lang.Class.forName(Class.java:1)")
                + line(1234, "system: credential chooser hooks=1")).get(Process.SYSTEM);
        assertEquals(2, system.size());
        assertEquals("file picker", system.get(0).name);
        assertEquals("java.lang.ClassNotFoundException: com.android.server.wm.Missing", system.get(0).error);
        assertEquals("", system.get(1).error);
    }

    @Test
    public void readsOtherFailures() {
        Map<Process, List<Result>> hooks = HookLog.parse(line(1, "scanner: MiFiDoBean not found")
                + line(2, "securitycenter: hook failed")
                + line(3, "settings: hook a.b.Picker.setDefaultKey failed"));
        assertEquals("MiFiDoBean", hooks.get(Process.SCANNER).get(0).name);
        assertEquals("not found", hooks.get(Process.SCANNER).get(0).error);
        assertEquals("failed", hooks.get(Process.SECURITY_CENTER).get(0).error);
        assertEquals("a.b.Picker.setDefaultKey", hooks.get(Process.SETTINGS).get(0).name);
    }

    @Test
    public void aNewProcessReplacesTheOldResults() {
        List<Result> system = HookLog.parse(line(1234, "system: file picker hook failed")
                + line(5678, "system: hybrid service hooks=2")).get(Process.SYSTEM);
        assertEquals(1, system.size());
        assertEquals("hybrid service", system.get(0).name);
    }

    @Test
    public void ignoresOtherLines() {
        assertTrue(HookLog.parse("").isEmpty());
        assertTrue(HookLog.parse(line(1, "securitycenter: blocked autofill_service=x")).isEmpty());
    }
}
