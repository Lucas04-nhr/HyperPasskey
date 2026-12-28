// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Lucas04-nhr

package top.lucas04.hyperpasskey;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads from the log which hooks each process installed, so that the troubleshooting page can name the
 * one that does not fit the ROM. The hooks do not report this themselves: new code in them would ask
 * every user for a restart. No Android imports, so the JVM unit tests cover it.
 */
final class HookLog {
    enum Process { SYSTEM, SETTINGS, SECURITY_CENTER, SCANNER }

    /** One hook; {@link #error} is empty when it is installed. */
    static final class Result {
        final String name;
        final String error;

        Result(String name, String error) {
            this.name = name;
            this.error = error;
        }
    }

    /** A line of "logcat -v threadtime": the process id and the message. */
    private static final Pattern LINE = Pattern.compile("^\\S+\\s+\\S+\\s+(\\d+)\\s+\\d+\\s+[A-Z]\\s+HyperNative\\s*: (.*)$");
    /** As the hooks write it: "system: file picker hooks=1". */
    private static final Pattern INSTALLED =
            Pattern.compile("^(system|settingsprovider|settings|securitycenter|scanner): (.+?) hooks?=(\\d+)$");
    /** "system: file picker hook failed", "settings: hook a.b.Class.method failed", "scanner: MiFiDoBean not found". */
    private static final Pattern FAILED = Pattern.compile(
            "^(system|settingsprovider|settings|securitycenter|scanner): (?:hook )?(.+?)(?: hook)? (failed|not found)$");
    private static final Pattern THROWABLE = Pattern.compile("^[\\w.$]+(?:Exception|Error)\\b.*");

    private HookLog() {}

    /** Only what the latest run of each process logged; a process without any lines is missing. */
    static Map<Process, List<Result>> parse(String log) {
        Map<Process, Map<String, String>> found = new EnumMap<>(Process.class);
        Map<Process, String> pids = new EnumMap<>(Process.class);
        // The failure that the next line may explain, because the exception follows the message
        Map<String, String> failed = null;
        String failedName = null;
        String failedPid = null;
        for (String line : log.split("\\r?\\n")) {
            Matcher match = LINE.matcher(line);
            if (!match.matches()) continue;
            String pid = match.group(1);
            String message = match.group(2);
            if (failed != null && pid.equals(failedPid) && THROWABLE.matcher(message).matches()) {
                failed.put(failedName, message);
                failed = null;
                continue;
            }
            Matcher installed = INSTALLED.matcher(message);
            Matcher failure = FAILED.matcher(message);
            boolean isInstalled = installed.matches();
            if (!isInstalled && !failure.matches()) continue;
            Matcher result = isInstalled ? installed : failure;
            Process process = process(result.group(1));
            if (!pid.equals(pids.put(process, pid))) found.put(process, new LinkedHashMap<>());
            Map<String, String> results = found.get(process);
            String name = result.group(2);
            failed = null;
            if (isInstalled) {
                results.put(name, installed.group(3).equals("0") ? "method not found" : "");
            } else {
                results.put(name, failure.group(3));
                failed = results;
                failedName = name;
                failedPid = pid;
            }
        }
        Map<Process, List<Result>> out = new EnumMap<>(Process.class);
        found.forEach((process, results) -> {
            List<Result> list = new ArrayList<>();
            results.forEach((name, error) -> list.add(new Result(name, error)));
            out.put(process, list);
        });
        return out;
    }

    private static Process process(String prefix) {
        switch (prefix) {
            case "settings":
                return Process.SETTINGS;
            case "securitycenter":
                return Process.SECURITY_CENTER;
            case "scanner":
                return Process.SCANNER;
            default:
                // The settings provider runs in system_server
                return Process.SYSTEM;
        }
    }
}
