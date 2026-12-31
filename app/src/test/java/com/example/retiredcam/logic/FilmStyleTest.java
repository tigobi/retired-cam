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
    public void dialLabelsIdentifyEachStyle() {
        assertEquals("EXP98", FilmStyle.EXP_98.getDialLabel());
        assertEquals("H44", FilmStyle.HELIOS_44.getDialLabel());
        assertEquals("SX70", FilmStyle.POLAROID_SX70.getDialLabel());
        assertEquals("800T", FilmStyle.CINE_800T.getDialLabel());
        assertEquals("'05", FilmStyle.CCD_2005.getDialLabel());
        assertEquals("H\u00B72\u00D7", FilmStyle.HOLGA_2X.getDialLabel());
    }

    @Test
    public void cameraMetadataMatchesUpgradedLineupWithoutFocalSuffixes() {
        assertCamera(FilmStyle.EXP_98, "EXP '98",
                0xFFFFE0EE, FilmStyle.DateStampStyle.QUARTZ, false,
                HighlightBloomStyle.EXPIRED_MAGENTA, "RetiredCam EXP '98");
        assertCamera(FilmStyle.HELIOS_44, "HELIOS 44",
                0xFFFFE8C2, FilmStyle.DateStampStyle.NONE, false,
                HighlightBloomStyle.HELIOS_GOLDEN, "RetiredCam Helios 44");
        assertCamera(FilmStyle.POLAROID_SX70, "SX-70",
                0xFFFFF5DD, FilmStyle.DateStampStyle.NONE, false,
                HighlightBloomStyle.INSTANT_GLOW, "RetiredCam SX-70");
        assertCamera(FilmStyle.CINE_800T, "CINE 800T",
                0xFFE8F6FF, FilmStyle.DateStampStyle.NONE, false,
                HighlightBloomStyle.RED_HALATION, "RetiredCam Cine 800T");
        assertCamera(FilmStyle.CCD_2005, "CCD 2005",
                0xFFEBF3FF, FilmStyle.DateStampStyle.DIGITAL, false,
                HighlightBloomStyle.CCD_SPECULAR, "RetiredCam CCD 2005");
        assertCamera(FilmStyle.HOLGA_2X, "HOLGA 2\u00D7",
                0xFFFFEAD0, FilmStyle.DateStampStyle.NONE, true,
                HighlightBloomStyle.NONE, "RetiredCam Holga 2x");
        for (FilmStyle style : FilmStyle.values()) {
            assertFalse(style.getHudName().contains("MM"));
            assertFalse(style.getHudName().contains("40"));
            assertFalse(style.getHudName().contains("38"));
            assertFalse(style.getHudName().contains("35"));
            assertFalse(style.getHudName().contains("28"));
            assertFalse(style.getHudName().contains("50"));
        }
    }

    @Test
    public void highlightBloomProfilesMatchExactSpecs() {
        assertBloom(HighlightBloomStyle.HELIOS_GOLDEN, 0xFFFFCE85, 176, 0.48f,
                HighlightBloomStyle.Mode.WIDE);
        assertBloom(HighlightBloomStyle.INSTANT_GLOW, 0xFFFFF5DD, 190, 0.30f,
                HighlightBloomStyle.Mode.WIDE);
        assertBloom(HighlightBloomStyle.RED_HALATION, 0xFFFF2812, 182, 0.65f,
                HighlightBloomStyle.Mode.DUAL_LAYER);
        assertBloom(HighlightBloomStyle.CCD_SPECULAR, 0xFFE6F2FF, 202, 0.42f,
                HighlightBloomStyle.Mode.TIGHT);
        assertBloom(HighlightBloomStyle.EXPIRED_MAGENTA, 0xFFFF78B8, 188, 0.48f,
                HighlightBloomStyle.Mode.WIDE);
    }

    @Test
    public void legacyPersistedNamesMigrateSafelyWithoutThrowing() {
        assertSame(FilmStyle.HELIOS_44, FilmStyle.fromStoredName("CONTAX_T2"));
        assertSame(FilmStyle.HELIOS_44, FilmStyle.fromStoredName("contax_t2"));
        assertSame(FilmStyle.HELIOS_44, FilmStyle.fromStoredName("WARM_FILM"));
        assertSame(FilmStyle.CINE_800T, FilmStyle.fromStoredName("COLD_NIGHT"));
        assertSame(FilmStyle.EXP_98, FilmStyle.fromStoredName("HARD_BW"));
        assertSame(FilmStyle.EXP_98, FilmStyle.fromStoredName("GR_IIIX"));
        assertSame(FilmStyle.EXP_98, FilmStyle.fromStoredName("gr_iiix"));
        assertSame(FilmStyle.HOLGA_2X, FilmStyle.fromStoredName("LOMO_CROSS"));
        assertSame(FilmStyle.CCD_2005, FilmStyle.fromStoredName("CCD_2005"));
        assertSame(FilmStyle.EXP_98, FilmStyle.fromStoredName("EXP_98"));
        assertSame(FilmStyle.HOLGA_2X, FilmStyle.fromStoredName("DOUBLE_EXPOSURE"));
        assertSame(FilmStyle.HOLGA_2X, FilmStyle.fromStoredName(" \u0000double_exposure "));
        assertSame(FilmStyle.POLAROID_SX70, FilmStyle.fromStoredName("MJU_II"));
        assertSame(FilmStyle.POLAROID_SX70, FilmStyle.fromStoredName("polaroid_sx70"));
        assertNull(FilmStyle.fromStoredName("UNKNOWN_CAMERA"));
        assertNull(FilmStyle.fromStoredName(null));
        assertNull(FilmStyle.fromStoredName(""));
        assertSame(FilmStyle.CCD_2005,
                FilmStyle.fromStoredNameOrFallback("UNKNOWN_CAMERA", FilmStyle.CCD_2005));
    }

    private static void assertCamera(FilmStyle style, String hudName, int flashTint,
                                     FilmStyle.DateStampStyle dateStyle, boolean doubleExposure,
                                     HighlightBloomStyle bloomStyle, String exifModel) {
        assertEquals(hudName, style.getHudName());
        assertEquals(flashTint, style.getScreenFlashTint());
        assertEquals(dateStyle, style.getDateStampStyle());
        assertEquals(dateStyle != FilmStyle.DateStampStyle.NONE, style.hasDateStamp());
        assertEquals(doubleExposure, style.isDoubleExposure());
        assertEquals(bloomStyle, style.getHighlightBloomStyle());
        assertEquals(exifModel, style.getExifCameraModel());
    }

    private static void assertBloom(HighlightBloomStyle style, int tint, int threshold,
                                    float alpha, HighlightBloomStyle.Mode mode) {
        assertEquals(tint, style.getTintColor());
        assertEquals(threshold, style.getThreshold());
        assertEquals(alpha, style.getAlpha(), 0.001f);
        assertEquals(mode, style.getMode());
        assertTrue(alpha > 0f);
    }
}
