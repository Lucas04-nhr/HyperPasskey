// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Lucas04-nhr

package hookprint;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Copies the upstream sources that the app is built from (hooks, resources and Xposed metadata) to an
 * output folder, with this fork's package name instead of the upstream one, and fills in the
 * fingerprint of the hooks.
 *
 * <p>The fingerprint is a SHA-256 of what a running system only loads again after a restart: the code
 * of the hook class, of every class of the app that it uses, and the Xposed metadata. The app compares
 * its own with that of the hooks in system_server, so an update that only changes the UI needs no
 * restart.
 */
public final class UpstreamSources {
    private static final String UPSTREAM_ID = "pro.dotslash.hypernative";
    private static final String HOOK_ENTRY = "Hook";
    /** Placeholder in Hook.java. It is part of the hashed code, the fingerprint itself is not. */
    private static final String PLACEHOLDER = "@HOOK_PRINT@";
    /** The shared UI code. The fingerprint does not cover it, so the hooks must not use it. */
    private static final String UI_PACKAGE = "io.github.local.esimh4ui";

    /** String, text block and character literals are matched too, so that "//" inside them is kept. */
    private static final Pattern JAVA_TOKEN = Pattern.compile(
            "\"\"\"(?:\\\\.|[^\\\\])*?\"\"\"|\"(?:\\\\.|[^\"\\\\\\n])*+\"|'(?:\\\\.|[^'\\\\\\n])*+'|//[^\\n]*|/\\*.*?\\*/",
            Pattern.DOTALL);
    private static final Pattern WORD = Pattern.compile("\\w+");

    private UpstreamSources() {}

    /**
     * Fills {@code out} with the folders java, res and resources.
     *
     * @param appSources folder of the fork's own classes, which the hooks may use as well
     * @return the fingerprint
     */
    public static String prepare(Path root, Path appSources, Path out, String appId) throws IOException {
        deleteTree(out);
        Map<String, Path> classes = new TreeMap<>();
        for (Path file : files(appSources)) classes.put(className(file), file);
        List<Path> sources = files(root.resolve("src"));
        for (Path file : sources) {
            if (classes.put(className(file), file) != null) {
                throw new IOException(file + " has the same name as a class in " + appSources);
            }
        }

        Path metadata = root.resolve("META-INF/xposed");
        String print = fingerprint(classes, files(metadata));
        copy(root.resolve("src"), sources, out.resolve("java"), appId, print);
        copy(metadata, files(metadata), out.resolve("resources/META-INF/xposed"), appId, print);
        Path res = root.resolve("res");
        copy(res, files(res), out.resolve("res"), appId, print);
        return print;
    }

    private static String fingerprint(Map<String, Path> classes, List<Path> metadata) throws IOException {
        Map<String, String> parts = new TreeMap<>();
        Deque<String> pending = new ArrayDeque<>(List.of(HOOK_ENTRY));
        while (!pending.isEmpty()) {
            String name = pending.pop();
            if (parts.containsKey("hook/" + name)) continue;
            if (!classes.containsKey(name)) throw new IOException("Hook class " + name + " not found");
            String code = code(read(classes.get(name)));
            if (code.contains(UI_PACKAGE)) {
                throw new IOException(name + " is used by the hooks and must not use " + UI_PACKAGE);
            }
            parts.put("hook/" + name, code);
            Matcher word = WORD.matcher(code);
            while (word.find()) {
                if (classes.containsKey(word.group())) pending.push(word.group());
            }
        }
        String hook = parts.get("hook/" + HOOK_ENTRY);
        if (!hook.contains(PLACEHOLDER) || !hook.contains("HOOK_PRINT_KEY.equals(")) {
            throw new IOException("Hook.java does not report its fingerprint: was that code removed?");
        }
        for (Path file : metadata) parts.put("xposed/" + file.getFileName(), read(file));
        StringBuilder lines = new StringBuilder();
        parts.forEach((name, text) -> lines.append(sha256(text)).append("  ").append(name).append('\n'));
        return sha256(lines.toString());
    }

    /** A Java file without comments, blank lines and indentation. */
    static String code(String source) {
        String code = JAVA_TOKEN.matcher(source).replaceAll(token ->
                token.group().startsWith("/") ? " " : Matcher.quoteReplacement(token.group()));
        StringBuilder result = new StringBuilder();
        code.lines().map(String::strip).filter(line -> !line.isEmpty())
                .forEach(line -> result.append(line).append('\n'));
        return result.toString();
    }

    private static void copy(Path from, List<Path> files, Path to, String appId, String print) throws IOException {
        for (Path file : files) {
            String path = from.relativize(file).toString()
                    .replace(UPSTREAM_ID.replace('.', '/'), appId.replace('.', '/'));
            Path target = to.resolve(path);
            Files.createDirectories(target.getParent());
            if (path.matches(".*\\.(java|kt|xml|list|prop)")) {
                Files.writeString(target, read(file).replace(UPSTREAM_ID, appId).replace(PLACEHOLDER, print));
            } else {
                Files.copy(file, target);
            }
        }
    }

    /** All files below {@code folder} in a fixed order, without hidden ones such as .DS_Store. */
    private static List<Path> files(Path folder) throws IOException {
        try (Stream<Path> found = Files.walk(folder)) {
            return found.filter(Files::isRegularFile)
                    .filter(file -> !file.getFileName().toString().startsWith(".")).sorted().toList();
        }
    }

    private static void deleteTree(Path folder) throws IOException {
        if (!Files.exists(folder)) return;
        List<Path> found;
        try (Stream<Path> walk = Files.walk(folder)) {
            found = walk.sorted(Comparator.reverseOrder()).toList();
        }
        for (Path path : found) Files.delete(path);
    }

    private static String className(Path file) {
        return file.getFileName().toString().replaceFirst("\\.[^.]+$", "");
    }

    private static String read(Path file) throws IOException {
        return Files.readString(file).replace("\r\n", "\n");
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
