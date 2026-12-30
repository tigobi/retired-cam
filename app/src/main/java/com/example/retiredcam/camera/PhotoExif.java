package com.example.retiredcam.camera;

import android.content.ContentResolver;
import android.net.Uri;

import androidx.exifinterface.media.ExifInterface;

import java.io.IOException;
import java.io.InputStream;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Reads the Retired Camera EXIF identity/style tag and capture date from MediaStore JPEGs.
 */
public final class PhotoExif {
    private static final String EXIF_DATE_PATTERN = "yyyy:MM:dd HH:mm:ss";

    private PhotoExif() {
    }

    public static Metadata read(ContentResolver resolver, Uri uri, long fallbackDateMillis) {
        String rawComment = null;
        String cameraModel = null;
        long dateMillis = fallbackDateMillis;
        try (InputStream input = resolver.openInputStream(uri)) {
            if (input != null) {
                ExifInterface exif = new ExifInterface(input);
                rawComment = exif.getAttribute(ExifInterface.TAG_USER_COMMENT);
                cameraModel = exif.getAttribute(ExifInterface.TAG_MODEL);
                String rawDate = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL);
                if (rawDate == null || rawDate.trim().isEmpty()) {
                    rawDate = exif.getAttribute(ExifInterface.TAG_DATETIME);
                }
                if (rawDate != null && !rawDate.trim().isEmpty()) {
                    SimpleDateFormat parser = new SimpleDateFormat(EXIF_DATE_PATTERN, Locale.US);
                    parser.setLenient(false);
                    try {
                        Date parsed = parser.parse(rawDate.trim());
                        if (parsed != null) {
                            dateMillis = parsed.getTime();
                        }
                    } catch (ParseException ignored) {
                        // Keep MediaStore's timestamp as a safe fallback.
                    }
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // Missing or malformed EXIF should never prevent viewing/deleting the frame.
        }
        return new Metadata(normalizeStyleTag(rawComment),
                normalizeStyleTag(cameraModel), dateMillis);
    }

    /**
     * Removes EXIF padding/NUL bytes while preserving the stored style enum name or custom tag.
     */
    public static String normalizeStyleTag(String rawTag) {
        if (rawTag == null) {
            return "";
        }
        return rawTag.replace("\u0000", "").trim();
    }

    public static final class Metadata {
        private final String styleTag;
        private final String cameraModel;
        private final long dateMillis;

        public Metadata(String styleTag, String cameraModel, long dateMillis) {
            this.styleTag = styleTag;
            this.cameraModel = cameraModel;
            this.dateMillis = dateMillis;
        }

        public String getStyleTag() {
            return styleTag;
        }

        public String getCameraModel() {
            return cameraModel;
        }

        public long getDateMillis() {
            return dateMillis;
        }
    }
}
