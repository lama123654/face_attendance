package com.example.attendancesystem.util;

import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Saves downloaded report files to the phone's Downloads folder and opens them. */
public final class FileSaver {

    private FileSaver() {
    }

    /** Result of saving: where the file is, and a Uri to open it (null on old Android). */
    public static class Saved {
        public final String location;
        public final Uri openUri;

        Saved(String location, Uri openUri) {
            this.location = location;
            this.openUri = openUri;
        }
    }

    /** Runs on a background thread (it reads the whole download). */
    public static Saved save(Context context, InputStream input, String fileName, String mimeType)
            throws IOException {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Android 10+: the shared Downloads folder, no storage permission needed
            ContentResolver resolver = context.getContentResolver();
            ContentValues values = new ContentValues();
            values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
            values.put(MediaStore.Downloads.MIME_TYPE, mimeType);
            values.put(MediaStore.Downloads.IS_PENDING, 1);
            Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (uri == null) {
                throw new IOException("Couldn't create the file in Downloads");
            }
            try (OutputStream out = resolver.openOutputStream(uri)) {
                copy(input, out);
            }
            values.clear();
            values.put(MediaStore.Downloads.IS_PENDING, 0); // file is complete
            resolver.update(uri, values, null, null);
            return new Saved("Downloads/" + fileName, uri);
        }

        // Android 8-9: the app's own Downloads folder (no permission needed)
        File folder = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        File file = new File(folder, fileName);
        try (OutputStream out = new FileOutputStream(file)) {
            copy(input, out);
        }
        return new Saved(file.getAbsolutePath(), null);
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        if (out == null) {
            throw new IOException("Couldn't open the file for writing");
        }
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
    }

    /** Opens the file with an installed app (e.g. a PDF viewer). False if none is installed. */
    public static boolean open(Context context, Uri uri, String mimeType) {
        Intent intent = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, mimeType)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            context.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException e) {
            return false;
        }
    }
}
