package com.example.retiredcam.camera;

import android.content.ContentResolver;
import android.net.Uri;

import androidx.exifinterface.media.ExifInterface;

import com.example.retiredcam.logic.FilmStyle;

import java.io.IOException;
import java.io.InputStream;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Reads the Retired Camera EXIF identity/style tags and capture date from MediaStore JPEGs.
 */
public final class PhotoExif {
    public static final String UNKNOWN_STYLE = "UNKNOWN";
    private static final String EXIF_DATE_PATTERN = "yyyy:MM:dd HH:mm:ss";

    private PhotoExif() {
    }

    public static Metadata read(ContentResolver resolver, Uri uri, long fallbackDateMillis) {
        String rawComment = null;
        long dateMillis = fallbackDateMillis;
        try (InputStream input = resolver.openInputStream(uri)) {
            if (input != null) {
                ExifInterface exif = new ExifInterface(input);
                rawComment = exif.getAttribute(ExifInterface.TAG_USER_COMMENT);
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
        return new Metadata(styleLabelForTag(rawComment), dateMillis);
    }

    public static String styleLabelForTag(String rawTag) {
        if (rawTag == null) {
            return UNKNOWN_STYLE;
        }
        String cleaned = rawTag.replace("\u0000", "").trim();
        if (cleaned.isEmpty()) {
            return UNKNOWN_STYLE;
        }
        try {
            return FilmStyle.valueOf(cleaned).getDisplayLabel();
        } catch (IllegalArgumentException ignored) {
            return cleaned.toUpperCase(Locale.US);
        }
    }

    public static final class Metadata {
        private final String styleLabel;
        private final long dateMillis;

        public Metadata(String styleLabel, long dateMillis) {
            this.styleLabel = styleLabel;
            this.dateMillis = dateMillis;
        }

        public String getStyleLabel() {
            return styleLabel;
        }

        public long getDateMillis() {
            return dateMillis;
        }
    }
}
