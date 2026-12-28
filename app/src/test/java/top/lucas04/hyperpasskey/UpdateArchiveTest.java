// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Lucas04-nhr

package top.lucas04.hyperpasskey;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class UpdateArchiveTest {
    private static final String ARCHIVE = "HyperPasskey-v2.0.0-nightly.1002.zip";
    private static final String APK = "HyperPasskey-v2.0.0-nightly.1002.apk";
    private static final byte[] CONTENT = "apk content".getBytes(StandardCharsets.UTF_8);
    private static final String SHA256 = "d9fe3a286458d5c5cc93a3b4e8acb2e1e9cbb976f0312a35520fe79f2d63807d";

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    private File zip(String name, byte[] apk, String checksum) throws IOException {
        File file = folder.newFile();
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(file))) {
            out.putNextEntry(new ZipEntry(name));
            out.write(apk);
            out.closeEntry();
            if (checksum != null) {
                out.putNextEntry(new ZipEntry(name + ".sha256"));
                out.write((checksum + "  " + name + "\n").getBytes(StandardCharsets.US_ASCII));
                out.closeEntry();
            }
        }
        return file;
    }

    private void assertRefused(File archive) {
        File target = new File(folder.getRoot(), "update.apk");
        assertThrows(IOException.class, () -> UpdateArchive.extractApk(archive, ARCHIVE, target));
        assertFalse(target.exists());
    }

    @Test
    public void namesTheApkInside() {
        assertTrue(UpdateArchive.isArchive(ARCHIVE));
        assertFalse(UpdateArchive.isArchive(APK));
        assertEquals(APK, UpdateArchive.apkName(ARCHIVE));
    }

    @Test
    public void extractsTheApk() throws IOException {
        File target = new File(folder.getRoot(), "update.apk");
        UpdateArchive.extractApk(zip(APK, CONTENT, SHA256), ARCHIVE, target);
        assertArrayEquals(CONTENT, Files.readAllBytes(target.toPath()));
    }

    @Test
    public void refusesAnApkThatDoesNotMatchItsChecksum() throws IOException {
        assertRefused(zip(APK, new byte[] {1}, SHA256));
    }

    @Test
    public void refusesAnArchiveWithoutTheApkOrItsChecksum() throws IOException {
        assertRefused(zip("other.apk", CONTENT, SHA256));
        assertRefused(zip(APK, CONTENT, null));
        assertRefused(zip(APK, CONTENT, "not a checksum"));
    }
}
