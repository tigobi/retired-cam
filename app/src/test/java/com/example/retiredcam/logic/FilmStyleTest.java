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
        assertEquals("GR40", FilmStyle.GR_IIIX.getDialLabel());
        assertEquals("T2", FilmStyle.CONTAX_T2.getDialLabel());
        assertEquals("SX70", FilmStyle.POLAROID_SX70.getDialLabel());
        assertEquals("800T", FilmStyle.CINE_800T.getDialLabel());
        assertEquals("'05", FilmStyle.CCD_2005.getDialLabel());
        assertEquals("H\u00B72\u00D7", FilmStyle.HOLGA_2X.getDialLabel());
    }

    @Test
    public void iconicCameraMetadataMatchesSpecification() {
        assertCamera(FilmStyle.GR_IIIX, "GR IIIx \u00B7 40MM", 40, CameraAspectRatio.RATIO_3_2,
                0xFFF5F5F5, FilmStyle.DateStampStyle.NONE, false,
                HighlightBloomStyle.NONE);
        assertCamera(FilmStyle.CONTAX_T2, "CONTAX T2 \u00B7 38MM", 38, CameraAspectRatio.RATIO_3_2,
                0xFFFFF0D6, FilmStyle.DateStampStyle.QUARTZ, false,
                HighlightBloomStyle.WARM_PRO_MIST);
        assertCamera(FilmStyle.POLAROID_SX70, "SX-70 \u00B7 35MM", 35, CameraAspectRatio.RATIO_1_1,
                0xFFF0F6FF, FilmStyle.DateStampStyle.NONE, false,
                HighlightBloomStyle.INSTANT_GLOW);
        assertCamera(FilmStyle.CINE_800T, "CINE 800T \u00B7 28MM", 28, CameraAspectRatio.RATIO_16_9,
                0xFFE8F6FF, FilmStyle.DateStampStyle.NONE, false,
                HighlightBloomStyle.RED_HALATION);
        assertCamera(FilmStyle.CCD_2005, "CCD 2005 \u00B7 28MM", 28, CameraAspectRatio.RATIO_4_3,
                0xFFEBF3FF, FilmStyle.DateStampStyle.DIGITAL, false,
                HighlightBloomStyle.CCD_SPECULAR);
        assertCamera(FilmStyle.HOLGA_2X, "HOLGA 2\u00D7 \u00B7 50MM", 50, CameraAspectRatio.RATIO_1_1,
                0xFFFFEAD0, FilmStyle.DateStampStyle.NONE, true,
                HighlightBloomStyle.NONE);
        assertEquals("RetiredCam GR-IIIx (40mm)", FilmStyle.GR_IIIX.getExifCameraModel());
    }

    @Test
    public void highlightBloomProfilesMatchExactSpecs() {
        assertBloom(HighlightBloomStyle.WARM_PRO_MIST, 0xFFFFE6C4, 195, 0.36f,
                HighlightBloomStyle.Mode.WIDE);
        assertBloom(HighlightBloomStyle.INSTANT_GLOW, 0xFFFFF5DD, 190, 0.30f,
                HighlightBloomStyle.Mode.WIDE);
        assertBloom(HighlightBloomStyle.RED_HALATION, 0xFFFF2812, 182, 0.65f,
                HighlightBloomStyle.Mode.DUAL_LAYER);
        assertBloom(HighlightBloomStyle.CCD_SPECULAR, 0xFFE6F2FF, 202, 0.42f,
                HighlightBloomStyle.Mode.TIGHT);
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
        assertSame(FilmStyle.POLAROID_SX70, FilmStyle.fromStoredName("MJU_II"));
        assertSame(FilmStyle.GR_IIIX, FilmStyle.fromStoredName("GR_IIIX"));
        assertSame(FilmStyle.POLAROID_SX70, FilmStyle.fromStoredName("polaroid_sx70"));
        assertNull(FilmStyle.fromStoredName("UNKNOWN_CAMERA"));
        assertNull(FilmStyle.fromStoredName(null));
        assertNull(FilmStyle.fromStoredName(""));
        assertSame(FilmStyle.CCD_2005,
                FilmStyle.fromStoredNameOrFallback("UNKNOWN_CAMERA", FilmStyle.CCD_2005));
    }

    private static void assertCamera(FilmStyle style, String hudName, int focalMm,
                                     CameraAspectRatio aspectRatio, int flashTint,
                                     FilmStyle.DateStampStyle dateStyle, boolean doubleExposure,
                                     HighlightBloomStyle bloomStyle) {
        assertEquals(hudName, style.getHudName());
        assertEquals(focalMm, style.getNativeFocalLengthMm());
        assertEquals(aspectRatio, style.getAspectRatio());
        assertEquals(flashTint, style.getScreenFlashTint());
        assertEquals(dateStyle, style.getDateStampStyle());
        assertEquals(dateStyle != FilmStyle.DateStampStyle.NONE, style.hasDateStamp());
        assertEquals(doubleExposure, style.isDoubleExposure());
        assertEquals(bloomStyle, style.getHighlightBloomStyle());
        assertFalse(style.getExifCameraModel().isEmpty());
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
