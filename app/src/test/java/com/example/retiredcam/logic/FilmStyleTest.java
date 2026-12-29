package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.EnumSet;

public class FilmStyleTest {

    @Test
    public void hasExactlySixUniqueStylesWithExpectedLabels() {
        FilmStyle[] styles = FilmStyle.values();
        assertEquals(6, styles.length);
        assertEquals(EnumSet.allOf(FilmStyle.class), EnumSet.of(styles[0], styles)); // verifies no duplicates

        assertEquals("CCD 2005", FilmStyle.CCD_2005.getDisplayLabel());
        assertEquals("WARM GOLD", FilmStyle.WARM_FILM.getDisplayLabel());
        assertEquals("CINE NIGHT", FilmStyle.COLD_NIGHT.getDisplayLabel());
        assertEquals("HARD B&W", FilmStyle.HARD_BW.getDisplayLabel());
        assertEquals("LOMO CROSS", FilmStyle.LOMO_CROSS.getDisplayLabel());
        assertEquals("DEFECT: DOUBLE EXP", FilmStyle.DOUBLE_EXPOSURE.getDisplayLabel());
    }

    @Test
    public void dialLabelsIdentifyEachStyleInLiveMode() {
        assertEquals("'05", FilmStyle.CCD_2005.getDialLabel());
        assertEquals("GOLD", FilmStyle.WARM_FILM.getDialLabel());
        assertEquals("CINE", FilmStyle.COLD_NIGHT.getDialLabel());
        assertEquals("B&W", FilmStyle.HARD_BW.getDialLabel());
        assertEquals("LOMO", FilmStyle.LOMO_CROSS.getDialLabel());
        assertEquals("2\u00D7", FilmStyle.DOUBLE_EXPOSURE.getDialLabel());
    }
}
