package com.example.retiredcam.camera;

import static org.junit.Assert.assertEquals;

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
}
