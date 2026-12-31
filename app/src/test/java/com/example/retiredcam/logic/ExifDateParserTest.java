package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;

import org.junit.Test;

public class ExifDateParserTest {

    @Test
    public void parsesStandardExifDateTime() {
        TimeZone original = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
            Calendar expected = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US);
            expected.clear();
            expected.set(2024, Calendar.MARCH, 9, 14, 5, 33);
            assertEquals(expected.getTimeInMillis(),
                    ExifDateParser.parseExifDate("2024:03:09 14:05:33", 123L));
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @Test
    public void fallsBackForMissingOrMalformedDates() {
        assertEquals(777L, ExifDateParser.parseExifDate(null, 777L));
        assertEquals(777L, ExifDateParser.parseExifDate("   ", 777L));
        assertEquals(777L, ExifDateParser.parseExifDate("not-a-date", 777L));
        assertEquals(777L, ExifDateParser.parseExifDate("2024:13:40 99:99:99", 777L));
    }

    @Test
    public void mapsRotationsAndMirrorsForAllExifOrientations() {
        int[] rotations = {0, 0, 180, 180, 90, 90, 270, 270};
        for (int orientation = 1; orientation <= 8; orientation++) {
            assertEquals("orientation " + orientation, rotations[orientation - 1],
                    ExifDateParser.rotationDegreesForOrientation(orientation));
        }
        assertFalse(ExifDateParser.isMirroredOrientation(1));
        assertTrue(ExifDateParser.isMirroredOrientation(2));
        assertFalse(ExifDateParser.isMirroredOrientation(3));
        assertTrue(ExifDateParser.isMirroredOrientation(4));
        assertTrue(ExifDateParser.isMirroredOrientation(5));
        assertFalse(ExifDateParser.isMirroredOrientation(6));
        assertTrue(ExifDateParser.isMirroredOrientation(7));
        assertFalse(ExifDateParser.isMirroredOrientation(8));
    }
}
