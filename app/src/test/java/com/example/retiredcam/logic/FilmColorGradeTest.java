package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FilmColorGradeTest {

    private static final int ALPHA = 3;

    @Test
    public void previewMatchesCaptureGradeForAllStandaloneStyles() {
        for (FilmStyle style : FilmStyle.values()) {
            if (style == FilmStyle.HOLGA_2X) {
                continue;
            }
            float[] capture = FilmColorGrade.captureMatrix(style);
            float[] preview = FilmColorGrade.previewMatrix(style);
            for (int i = 0; i < capture.length; i++) {
                assertEquals(style + " coefficient " + i, capture[i], preview[i], 0.0001f);
            }
        }
    }

    @Test
    public void exp98HasBoldMagentaVioletCastAndLiftedVioletShadows() {
        float[] m = FilmColorGrade.captureMatrix(FilmStyle.EXP_98);
        float[] mid = apply(m, 128, 128, 128);
        assertTrue("Red midtone strongly boosted", mid[0] > 150f);
        assertTrue("Green midtone pulled down", mid[1] < 128f);
        assertTrue("Blue midtone boosted", mid[2] > 150f);
        assertTrue("Magenta over green", mid[0] - mid[1] > 30f && mid[2] - mid[1] > 25f);

        float[] black = apply(m, 0, 0, 0);
        assertEquals(14f, black[0], 0.75f);
        assertEquals(2f, black[1], 0.75f);
        assertEquals(24f, black[2], 0.75f);
        assertTrue("Violet shadow has blue greater than red", black[2] > black[0]);
    }

    @Test
    public void helios44IsWarmGoldenWithLiftedShadowsWhileSx70IsMilkyMintPastel() {
        float[] helios = FilmColorGrade.captureMatrix(FilmStyle.HELIOS_44);
        float[] sx70 = FilmColorGrade.captureMatrix(FilmStyle.POLAROID_SX70);
        float[] heliosBlack = apply(helios, 0, 0, 0);
        float[] sx70Black = apply(sx70, 0, 0, 0);
        assertEquals("HELIOS warm red shadow floor", 14f, heliosBlack[0], 0.75f);
        assertEquals("HELIOS warm green shadow floor", 10f, heliosBlack[1], 0.75f);
        assertEquals("HELIOS warm blue shadow floor", 2f, heliosBlack[2], 0.75f);
        assertTrue("HELIOS shadows stay warm", heliosBlack[0] > heliosBlack[1]
                && heliosBlack[1] > heliosBlack[2]);
        assertTrue("SX-70 shadows are lifted", sx70Black[0] > 20f && sx70Black[1] > 35f
                && sx70Black[2] > 35f);
        assertTrue("SX-70 mint shadows have G/B above R",
                sx70Black[1] > sx70Black[0] && sx70Black[2] > sx70Black[0]);

        float[] heliosMid = apply(helios, 128, 128, 128);
        float[] sx70Mid = apply(sx70, 128, 128, 128);
        assertTrue("HELIOS is warm golden", heliosMid[0] > heliosMid[1]
                && heliosMid[1] > heliosMid[2] && heliosMid[0] > heliosMid[2] + 15f);
        assertTrue("SX-70 midtones remain milky cool pastel",
                sx70Mid[1] >= sx70Mid[0] && sx70Mid[2] >= sx70Mid[0]);
        assertNotEquals(0f, Math.abs(heliosMid[0] - sx70Mid[0]));
    }

    @Test
    public void cine800THasStrongerCoolBlueOverRedSeparationThanCcd2005() {
        float[] cine = FilmColorGrade.captureMatrix(FilmStyle.CINE_800T);
        float[] ccd = FilmColorGrade.captureMatrix(FilmStyle.CCD_2005);
        float[] cineBlack = apply(cine, 0, 0, 0);
        float[] ccdBlack = apply(ccd, 0, 0, 0);
        float[] cineMid = apply(cine, 128, 128, 128);
        float[] ccdMid = apply(ccd, 128, 128, 128);

        assertTrue("CINE shadow floor sits deep in cyan-teal",
                cineBlack[2] >= 10f && cineBlack[2] > cineBlack[0] + 10f
                        && cineBlack[1] > cineBlack[0]);
        assertTrue("CINE blue-over-red separation stronger than CCD in shadows",
                (cineBlack[2] - cineBlack[0]) > (ccdBlack[2] - ccdBlack[0]) + 8f);
        assertTrue("CINE midtones are strongly cool teal",
                cineMid[2] > cineMid[1] && cineMid[1] > cineMid[0]
                        && cineMid[2] - cineMid[0] > 50f);
        assertTrue("CINE midtone blue-over-red separation exceeds CCD by 30+",
                (cineMid[2] - cineMid[0]) > (ccdMid[2] - ccdMid[0]) + 30f);
    }

    @Test
    public void holgaUsesDedicatedCaptureGradeAndPreviewCrossProcessRemainsDistinct() {
        float[] capture = FilmColorGrade.captureMatrix(FilmStyle.HOLGA_2X);
        float[] identity = {1, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 1, 0};
        for (int i = 0; i < identity.length; i++) {
            assertEquals(identity[i], capture[i], 0.0001f);
        }
        float[] preview = FilmColorGrade.previewMatrix(FilmStyle.HOLGA_2X);
        float[] mid = apply(preview, 128, 128, 128);
        assertTrue("HOLGA preview remains warm cross-process", mid[0] > mid[2]);
    }

    private static float[] apply(float[] m, float r, float g, float b) {
        float outR = m[0] * r + m[1] * g + m[2] * b + m[4];
        float outG = m[5] * r + m[6] * g + m[7] * b + m[9];
        float outB = m[10] * r + m[11] * g + m[12] * b + m[14];
        return new float[]{clamp(outR), clamp(outG), clamp(outB), ALPHA};
    }

    private static float clamp(float value) {
        return Math.max(0f, Math.min(255f, value));
    }

}
