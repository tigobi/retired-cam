package com.example.retiredcam.camera;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.IOException;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Objects;

/**
 * Saves processed bitmap frames as JPEG q=84 into Pictures/RetiredCamera using scoped MediaStore.
 * No storage permission is required on API 29+.
 */
public final class MediaStoreSaver {
    private static final String ALBUM_PATH = Environment.DIRECTORY_PICTURES + "/RetiredCamera";

    private MediaStoreSaver() {
    }

    public static Uri save(Context context, Bitmap bitmap) throws IOException {
        Objects.requireNonNull(context, "context");
        return save(context.getContentResolver(), bitmap, System.currentTimeMillis());
    }

    public static Uri save(ContentResolver resolver, Bitmap bitmap, long timestampMillis) throws IOException {
        Objects.requireNonNull(resolver, "resolver");
        Objects.requireNonNull(bitmap, "bitmap");
        if (bitmap.isRecycled()) {
            throw new IllegalArgumentException("Cannot save a recycled bitmap");
        }

        String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
                .format(new Date(timestampMillis));
        String fileName = "RETIRED_" + timestamp + ".jpg";

        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, fileName);
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        values.put(MediaStore.Images.Media.RELATIVE_PATH, ALBUM_PATH);
        values.put(MediaStore.Images.Media.IS_PENDING, 1);

        Uri collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        Uri uri = resolver.insert(collection, values);
        if (uri == null) {
            throw new IOException("MediaStore refused to create an image row");
        }

        boolean success = false;
        try {
            try (OutputStream output = resolver.openOutputStream(uri, "w")) {
                if (output == null) {
                    throw new IOException("Unable to open MediaStore output stream");
                }
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, FilmProcessor.OUTPUT_JPEG_QUALITY, output)) {
                    throw new IOException("Bitmap JPEG compression failed");
                }
                output.flush();
            }

            ContentValues publish = new ContentValues();
            publish.put(MediaStore.Images.Media.IS_PENDING, 0);
            resolver.update(uri, publish, null, null);
            success = true;
            return uri;
        } catch (IOException | RuntimeException error) {
            throw error;
        } finally {
            if (!success) {
                try {
                    resolver.delete(uri, null, null);
                } catch (RuntimeException ignored) {
                    // Preserve the original save failure.
                }
            }
        }
    }
}
