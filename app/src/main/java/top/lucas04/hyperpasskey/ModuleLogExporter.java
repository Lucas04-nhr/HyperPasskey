// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Lucas04-nhr
// Adapted from ModuleLogExporter.java of Hyper eSIM.

package top.lucas04.hyperpasskey;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Saves the log lines of the module and a read-only diagnostic report as a zip in the Download folder. */
final class ModuleLogExporter {
    /** Only the tags of this project, so that the file holds nothing from other apps. */
    private static final String LOGCAT = "logcat -b all -d -v threadtime " + Hook.TAG + ":V "
            + "HyperPasskey:V HyperPasskeyAbout:V HyperPasskeyLicenses:V HyperPasskey-Updates:V '*:S'";

    static final class Export {
        final String path;
        /** False without root: the hooks run in other processes, whose log this app cannot read. */
        final boolean hasModuleLog;

        private Export(String path, boolean hasModuleLog) {
            this.path = path;
            this.hasModuleLog = hasModuleLog;
        }
    }

    private ModuleLogExporter() {}

    /** Blocks: it reads the log with root. */
    static Export export(App app) throws IOException {
        // Before the file is created, because this can wait for the user to allow root
        RootShell.Result log = RootShell.run(LOGCAT);
        boolean hasLog = log.status == RootShell.Status.OK;
        String logText = hasLog ? log.output
                : "The log could not be read with root: " + log.status + "\n" + log.output;
        String report = DiagnosticReport.create(app);

        String name = "HyperPasskey-logs-"
                + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".zip";
        ContentResolver resolver = app.getContentResolver();
        ContentValues values = new ContentValues();
        values.put(MediaStore.Downloads.DISPLAY_NAME, name);
        values.put(MediaStore.Downloads.MIME_TYPE, "application/zip");
        values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
        values.put(MediaStore.Downloads.IS_PENDING, 1);
        Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (uri == null) throw new IOException("Could not create Download entry");
        try {
            try (OutputStream output = resolver.openOutputStream(uri)) {
                if (output == null) throw new IOException("Could not open Download entry");
                try (ZipOutputStream zip = new ZipOutputStream(output)) {
                    add(zip, "module-logcat.txt", logText);
                    add(zip, "diagnostics.txt", report);
                }
            }
            values.clear();
            values.put(MediaStore.Downloads.IS_PENDING, 0);
            if (resolver.update(uri, values, null, null) != 1) {
                throw new IOException("Could not publish Download entry");
            }
            return new Export(Environment.DIRECTORY_DOWNLOADS + "/" + name, hasLog);
        } catch (IOException | RuntimeException e) {
            try {
                resolver.delete(uri, null, null);
            } catch (RuntimeException cleanupError) {
                e.addSuppressed(cleanupError);
            }
            throw e;
        }
    }

    private static void add(ZipOutputStream zip, String name, String text) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
