// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Lucas04-nhr

package top.lucas04.hyperpasskey;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * The zip that a workflow run uploads: the APK and its checksum in the format of sha256sum.
 * nightly.link, which serves artifacts without a GitHub login, only supports zip files. No Android
 * imports, so the JVM unit tests cover it.
 */
final class UpdateArchive {
    private static final String SUFFIX = ".zip";
    /** Far above the size of the app; stops a broken archive from filling the storage. */
    private static final long MAX_APK_BYTES = 256L << 20;

    private UpdateArchive() {}

    static boolean isArchive(String fileName) {
        return fileName.endsWith(SUFFIX);
    }

    /** The name of the APK inside: both files have the same name, apart from the ending. */
    static String apkName(String archiveName) {
        return archiveName.substring(0, archiveName.length() - SUFFIX.length()) + ".apk";
    }

    /**
     * Writes the APK in {@code archive}, which was downloaded as {@code archiveName}, to {@code target}
     * and checks it. Leaves no file behind when it fails.
     */
    static void extractApk(File archive, String archiveName, File target) throws IOException {
        boolean done = false;
        try (ZipFile zip = new ZipFile(archive)) {
            String name = apkName(archiveName);
            String expected = checksum(zip, name + ".sha256");
            if (!expected.equals(extract(zip, name, target))) {
                throw new IOException("APK SHA-256 mismatch; installation blocked");
            }
            done = true;
        } finally {
            if (!done) target.delete();
        }
    }

    /** Returns the SHA-256 of what was written. */
    private static String extract(ZipFile zip, String name, File target) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
        try (InputStream in = open(zip, name); OutputStream out = new FileOutputStream(target)) {
            byte[] buffer = new byte[65536];
            long written = 0;
            int count;
            while ((count = in.read(buffer)) != -1) {
                written += count;
                if (written > MAX_APK_BYTES) throw new IOException(name + " is too large");
                digest.update(buffer, 0, count);
                out.write(buffer, 0, count);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static String checksum(ZipFile zip, String name) throws IOException {
        try (InputStream in = open(zip, name)) {
            String hash = new String(in.readNBytes(64), StandardCharsets.US_ASCII);
            if (!hash.matches("[0-9a-f]{64}")) throw new IOException(name + " is not a SHA-256 checksum");
            return hash;
        }
    }

    private static InputStream open(ZipFile zip, String name) throws IOException {
        ZipEntry entry = zip.getEntry(name);
        if (entry == null) throw new IOException(name + " is not in the downloaded archive");
        return zip.getInputStream(entry);
    }
}
