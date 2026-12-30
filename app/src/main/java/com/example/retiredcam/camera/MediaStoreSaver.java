package com.example.retiredcam.camera;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;

import androidx.exifinterface.media.ExifInterface;

import java.io.IOException;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Objects;

/**
 * Saves processed bitmap frames as JPEG q=84 into Pictures/RetiredCamera using scoped MediaStore.
 * Photo frames also receive Retired Camera EXIF identity/style tags before becoming visible.
 */
public final class MediaStoreSaver {
    public static final String ALBUM_PATH = Environment.DIRECTORY_PICTURES + "/RetiredCamera";
    public static final String EXIF_MAKE = "RETIRED";
    public static final String EXIF_MODEL = "CAM-480";
    public static final String COLLAGE_STYLE_TAG = "COLLAGE";
    public static final String LEGACY_CONTACT_SHEET_STYLE_TAG = "CONTACT_SHEET";
    public static final String COLLAGE_FILE_PREFIX = "RetiredCam_Collage_";
    private static final String PHOTO_FILE_PREFIX = "RETIRED_";
    private static final String EXIF_DATE_PATTERN = "yyyy:MM:dd HH:mm:ss";

    private MediaStoreSaver() {
    }

    /**
     * Saves an untagged bitmap without a style tag or camera EXIF block.
     */
    public static Uri save(Context context, Bitmap bitmap) throws IOException {
        Objects.requireNonNull(context, "context");
        return save(context.getContentResolver(), bitmap, System.currentTimeMillis(), null,
                EXIF_MODEL, 0);
    }

    /**
     * Saves a captured photo and writes Make/Model/UserComment/DateTimeOriginal EXIF tags.
     */
    public static Uri saveTagged(Context context, Bitmap bitmap, String styleTag) throws IOException {
        return saveTagged(context, bitmap, styleTag, System.currentTimeMillis());
    }

    public static Uri saveTagged(Context context, Bitmap bitmap, String styleTag, long timestampMillis)
            throws IOException {
        return saveTagged(context, bitmap, styleTag, timestampMillis, EXIF_MODEL, 0);
    }

    public static Uri saveTagged(Context context, Bitmap bitmap, String styleTag, long timestampMillis,
                                 String exifModel, int focalLength35mm) throws IOException {
        Objects.requireNonNull(context, "context");
        return save(context.getContentResolver(), bitmap, timestampMillis, styleTag,
                exifModel, focalLength35mm);
    }

    public static Uri save(ContentResolver resolver, Bitmap bitmap, long timestampMillis,
                           String styleTag) throws IOException {
        return save(resolver, bitmap, timestampMillis, styleTag, EXIF_MODEL, 0);
    }

    public static Uri save(ContentResolver resolver, Bitmap bitmap, long timestampMillis,
                           String styleTag, String exifModel, int focalLength35mm)
            throws IOException {
        return save(resolver, bitmap, timestampMillis, styleTag, exifModel, focalLength35mm,
                PHOTO_FILE_PREFIX);
    }

    /**
     * Saves an editorial collage with the dedicated RetiredCam_Collage_ filename prefix.
     */
    public static Uri saveCollage(Context context, Bitmap bitmap, long timestampMillis)
            throws IOException {
        Objects.requireNonNull(context, "context");
        return save(context.getContentResolver(), bitmap, timestampMillis,
                COLLAGE_STYLE_TAG, EXIF_MODEL, 0, COLLAGE_FILE_PREFIX);
    }

    private static Uri save(ContentResolver resolver, Bitmap bitmap, long timestampMillis,
                            String styleTag, String exifModel, int focalLength35mm,
                            String fileNamePrefix) throws IOException {
        Objects.requireNonNull(resolver, "resolver");
        Objects.requireNonNull(bitmap, "bitmap");
        if (bitmap.isRecycled()) {
            throw new IllegalArgumentException("Cannot save a recycled bitmap");
        }

        Date captureDate = new Date(timestampMillis);
        String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(captureDate);
        String fileName = fileNamePrefix + timestamp + ".jpg";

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

            if (styleTag != null && !styleTag.isEmpty()) {
                writePhotoExif(resolver, uri, captureDate, styleTag, exifModel, focalLength35mm);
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

    private static void writePhotoExif(ContentResolver resolver, Uri uri, Date captureDate,
                                       String styleTag, String exifModel, int focalLength35mm)
            throws IOException {
        try (ParcelFileDescriptor descriptor = resolver.openFileDescriptor(uri, "rw")) {
            if (descriptor == null) {
                throw new IOException("Unable to open saved JPEG for EXIF tagging");
            }
            ExifInterface exif = new ExifInterface(descriptor.getFileDescriptor());
            exif.setAttribute(ExifInterface.TAG_MAKE, EXIF_MAKE);
            exif.setAttribute(ExifInterface.TAG_MODEL,
                    exifModel == null || exifModel.isEmpty() ? EXIF_MODEL : exifModel);
            exif.setAttribute(ExifInterface.TAG_USER_COMMENT, styleTag);
            if (focalLength35mm > 0) {
                exif.setAttribute(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
                        Integer.toString(focalLength35mm));
            }
            exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL,
                    new SimpleDateFormat(EXIF_DATE_PATTERN, Locale.US).format(captureDate));
            exif.saveAttributes();
        }
    }
}
