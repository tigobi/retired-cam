package com.example.retiredcam.logic;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Pure-Java helpers for imported-photo EXIF capture dates and orientation transforms.
 */
public final class ExifDateParser {
    private static final String EXIF_DATE_PATTERN = "yyyy:MM:dd HH:mm:ss";

    private ExifDateParser() {
    }

    public static long parseExifDate(String rawDate, long fallbackMillis) {
        if (rawDate == null || rawDate.trim().isEmpty()) {
            return fallbackMillis;
        }
        SimpleDateFormat parser = new SimpleDateFormat(EXIF_DATE_PATTERN, Locale.US);
        parser.setLenient(false);
        try {
            Date parsed = parser.parse(rawDate.trim());
            return parsed != null ? parsed.getTime() : fallbackMillis;
        } catch (ParseException error) {
            return fallbackMillis;
        }
    }

    /**
     * Maps EXIF orientation 1..8 to the clockwise rotation applied before rendering. Mirrored
     * orientations expose their horizontal mirror through {@link #isMirroredOrientation(int)}.
     */
    public static int rotationDegreesForOrientation(int orientation) {
        switch (orientation) {
            case 3:
            case 4:
                return 180;
            case 5:
            case 6:
                return 90;
            case 7:
            case 8:
                return 270;
            case 1:
            case 2:
            default:
                return 0;
        }
    }

    /**
     * Whether the orientation requires a horizontal mirror after rotation (EXIF 2, 4, 5 or 7).
     */
    public static boolean isMirroredOrientation(int orientation) {
        return orientation == 2 || orientation == 4 || orientation == 5 || orientation == 7;
    }
}
