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
    public void headstampCodesIdentifyEachStyleForPeekMode() {
        assertEquals("'05", FilmStyle.CCD_2005.getHeadstampCode());
        assertEquals("AU", FilmStyle.WARM_FILM.getHeadstampCode());
        assertEquals("CN", FilmStyle.COLD_NIGHT.getHeadstampCode());
        assertEquals("BW", FilmStyle.HARD_BW.getHeadstampCode());
        assertEquals("LM", FilmStyle.LOMO_CROSS.getHeadstampCode());
        assertEquals("2\u00D7", FilmStyle.DOUBLE_EXPOSURE.getHeadstampCode());
    }
}
