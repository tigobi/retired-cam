package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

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
        assertEquals("GR40", FilmStyle.GR_IIIX.getDialLabel());
        assertEquals("T2", FilmStyle.CONTAX_T2.getDialLabel());
        assertEquals("MJU", FilmStyle.MJU_II.getDialLabel());
        assertEquals("800T", FilmStyle.CINE_800T.getDialLabel());
        assertEquals("'05", FilmStyle.CCD_2005.getDialLabel());
        assertEquals("H\u00B72\u00D7", FilmStyle.HOLGA_2X.getDialLabel());
    }

    @Test
    public void iconicCameraMetadataMatchesSpecification() {
        assertCamera(FilmStyle.GR_IIIX, "GR IIIx \u00B7 40MM", 40, 0xFFF5F5F5,
                FilmStyle.DateStampStyle.NONE, false);
        assertCamera(FilmStyle.CONTAX_T2, "CONTAX T2 \u00B7 38MM", 38, 0xFFFFF0D6,
                FilmStyle.DateStampStyle.NONE, false);
        assertCamera(FilmStyle.MJU_II, "MJU II \u00B7 35MM", 35, 0xFFF0F6FF,
                FilmStyle.DateStampStyle.QUARTZ, false);
        assertCamera(FilmStyle.CINE_800T, "CINE 800T \u00B7 28MM", 28, 0xFFE8F6FF,
                FilmStyle.DateStampStyle.NONE, false);
        assertCamera(FilmStyle.CCD_2005, "CCD 2005 \u00B7 28MM", 28, 0xFFEBF3FF,
                FilmStyle.DateStampStyle.DIGITAL, false);
        assertCamera(FilmStyle.HOLGA_2X, "HOLGA 2\u00D7 \u00B7 50MM", 50, 0xFFFFEAD0,
                FilmStyle.DateStampStyle.NONE, true);
        assertEquals("RetiredCam GR-IIIx (40mm)", FilmStyle.GR_IIIX.getExifCameraModel());
    }

    @Test
    public void legacyPersistedNamesMigrateSafelyWithoutThrowing() {
        assertSame(FilmStyle.CONTAX_T2, FilmStyle.fromStoredName("WARM_FILM"));
        assertSame(FilmStyle.CINE_800T, FilmStyle.fromStoredName("COLD_NIGHT"));
        assertSame(FilmStyle.GR_IIIX, FilmStyle.fromStoredName("HARD_BW"));
        assertSame(FilmStyle.HOLGA_2X, FilmStyle.fromStoredName("LOMO_CROSS"));
        assertSame(FilmStyle.CCD_2005, FilmStyle.fromStoredName("CCD_2005"));
        assertSame(FilmStyle.HOLGA_2X, FilmStyle.fromStoredName("DOUBLE_EXPOSURE"));
        assertSame(FilmStyle.HOLGA_2X, FilmStyle.fromStoredName(" \u0000double_exposure "));
        assertSame(FilmStyle.GR_IIIX, FilmStyle.fromStoredName("GR_IIIX"));
        assertNull(FilmStyle.fromStoredName("UNKNOWN_CAMERA"));
        assertNull(FilmStyle.fromStoredName(null));
        assertNull(FilmStyle.fromStoredName(""));
        assertSame(FilmStyle.CCD_2005,
                FilmStyle.fromStoredNameOrFallback("UNKNOWN_CAMERA", FilmStyle.CCD_2005));
    }

    private static void assertCamera(FilmStyle style, String hudName, int focalMm,
                                     int flashTint, FilmStyle.DateStampStyle dateStyle,
                                     boolean doubleExposure) {
        assertEquals(hudName, style.getHudName());
        assertEquals(focalMm, style.getNativeFocalLengthMm());
        assertEquals(flashTint, style.getScreenFlashTint());
        assertEquals(dateStyle, style.getDateStampStyle());
        assertEquals(dateStyle != FilmStyle.DateStampStyle.NONE, style.hasDateStamp());
        assertEquals(doubleExposure, style.isDoubleExposure());
        assertFalse(style.getExifCameraModel().isEmpty());
    }
}
