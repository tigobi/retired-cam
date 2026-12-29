package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.EnumSet;

public class FilmStyleTest {

    @Test
    public void hasExactlySixUniqueStyles() {
        FilmStyle[] styles = FilmStyle.values();
        assertEquals(6, styles.length);
        assertEquals(EnumSet.allOf(FilmStyle.class), EnumSet.of(styles[0], styles));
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
