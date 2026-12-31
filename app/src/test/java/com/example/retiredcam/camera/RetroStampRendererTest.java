package com.example.retiredcam.camera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.example.retiredcam.logic.FilmStyle;

import org.junit.Test;

import java.util.Calendar;
import java.util.GregorianCalendar;

public class RetroStampRendererTest {

    @Test
    public void formatsQuartzDateBackAsApostropheSixDigits() {
        Calendar calendar = new GregorianCalendar(2026, Calendar.DECEMBER, 30, 15, 42, 0);
        assertEquals("'26 12 30",
                RetroStampRenderer.formatQuartzDate(calendar.getTimeInMillis()));
    }

    @Test
    public void formatsQuartzDateBackWithZeroPaddedMonthDayAndTwoDigitYear() {
        Calendar calendar = new GregorianCalendar(2005, Calendar.JANUARY, 2, 0, 5, 0);
        assertEquals("'05 01 02",
                RetroStampRenderer.formatQuartzDate(calendar.getTimeInMillis()));
    }

    @Test
    public void formatsDigicamStampWithFullYearAnd24HourTime() {
        Calendar calendar = new GregorianCalendar(2026, Calendar.DECEMBER, 30, 15, 42, 0);
        assertEquals("2026/12/30 15:42",
                RetroStampRenderer.formatDigicamStamp(calendar.getTimeInMillis()));
    }

    @Test
    public void formatsDigicamMidnightAndAfternoonIn24HourClock() {
        Calendar midnight = new GregorianCalendar(2005, Calendar.JANUARY, 2, 0, 5, 0);
        assertEquals("2005/01/02 00:05",
                RetroStampRenderer.formatDigicamStamp(midnight.getTimeInMillis()));
        Calendar evening = new GregorianCalendar(2026, Calendar.JULY, 9, 23, 59, 0);
        assertEquals("2026/07/09 23:59",
                RetroStampRenderer.formatDigicamStamp(evening.getTimeInMillis()));
    }

    @Test
    public void quartzStampBelongsToExp98AndHeliosHasNone() {
        assertEquals(FilmStyle.DateStampStyle.QUARTZ, FilmStyle.EXP_98.getDateStampStyle());
        assertEquals(FilmStyle.DateStampStyle.DIGITAL, FilmStyle.CCD_2005.getDateStampStyle());
        assertEquals(FilmStyle.DateStampStyle.NONE, FilmStyle.HELIOS_44.getDateStampStyle());
        assertEquals(FilmStyle.DateStampStyle.NONE, FilmStyle.POLAROID_SX70.getDateStampStyle());
        assertEquals(FilmStyle.DateStampStyle.NONE, FilmStyle.CINE_800T.getDateStampStyle());
        assertEquals(FilmStyle.DateStampStyle.NONE, FilmStyle.HOLGA_2X.getDateStampStyle());
    }

    @Test
    public void measuredStampBoxAlwaysFitsInsideHorizontalMargins() {
        long timestamp = new GregorianCalendar(2026, Calendar.DECEMBER, 30, 15, 42, 0)
                .getTimeInMillis();
        int[][] frames = {
                {80, 107}, {120, 160}, {270, 360}, {480, 640}, {1080, 1440},
                {1440, 1080}, {1920, 1080}, {640, 640}, {100, 400}
        };
        FilmStyle.DateStampStyle[] styles = {
                FilmStyle.DateStampStyle.QUARTZ, FilmStyle.DateStampStyle.DIGITAL
        };
        float eps = 0.001f;
        for (int[] frame : frames) {
            for (FilmStyle.DateStampStyle style : styles) {
                RetroStampRenderer.StampMetrics m =
                        RetroStampRenderer.measureStamp(style, frame[0], frame[1], timestamp);
                String label = style + " " + frame[0] + "x" + frame[1];
                assertTrue(label + " left overflow",
                        m.getLeft() >= m.getMarginHorizontal() - eps);
                assertTrue(label + " right overflow",
                        m.getRight() <= frame[0] - m.getMarginHorizontal() + eps);
                assertTrue(label + " bottom overflow",
                        m.getBottom() <= frame[1] - m.getMarginBottom() + eps);
                assertTrue(label + " top overflow", m.getTop() >= 0f);
                assertTrue(label + " width mismatch",
                        Math.abs((m.getRight() - m.getLeft()) - m.getTotalWidth()) < eps);
            }
        }
    }

    @Test
    public void oversizedStampScalesGlyphHeightProportionallyToFitAllowedWidth() {
        // A deliberately overlong string exercises the proportional scale-down branch.
        String longText = "'26 12 30 12 30 12 30 12 30 12 30 12 30";
        int width = 120;
        int height = 160;
        float nominalGlyphHeight = Math.min(width, height) * 0.036f;
        RetroStampRenderer.StampMetrics m =
                RetroStampRenderer.measureQuartz(width, height, longText);
        float maxAllowedW = width - 2f * m.getMarginHorizontal();
        assertTrue("Should have scaled down", m.getGlyphHeight() < nominalGlyphHeight);
        assertTrue("Scaled stamp fits", m.getTotalWidth() <= maxAllowedW + 0.001f);
        assertEquals("Left margin honored", m.getMarginHorizontal(), m.getLeft(), 0.001f);
        assertTrue("Right margin honored",
                m.getRight() <= width - m.getMarginHorizontal() + 0.001f);
    }
}
