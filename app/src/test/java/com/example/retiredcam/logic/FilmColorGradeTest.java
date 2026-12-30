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
    public void contaxT2IsCrispGoldenWhileSx70IsMilkyMintPastel() {
        float[] contax = FilmColorGrade.captureMatrix(FilmStyle.CONTAX_T2);
        float[] sx70 = FilmColorGrade.captureMatrix(FilmStyle.POLAROID_SX70);
        float[] contaxBlack = apply(contax, 0, 0, 0);
        float[] sx70Black = apply(sx70, 0, 0, 0);
        assertEquals("CONTAX keeps deep blacks", 0f, contaxBlack[0], 0.01f);
        assertEquals(0f, contaxBlack[1], 0.01f);
        assertEquals(0f, contaxBlack[2], 0.01f);
        assertTrue("SX-70 shadows are lifted", sx70Black[0] > 20f && sx70Black[1] > 35f
                && sx70Black[2] > 35f);
        assertTrue("SX-70 mint shadows have G/B above R",
                sx70Black[1] > sx70Black[0] && sx70Black[2] > sx70Black[0]);

        float[] contaxMid = apply(contax, 128, 128, 128);
        float[] sx70Mid = apply(sx70, 128, 128, 128);
        assertTrue("CONTAX is warm golden", contaxMid[0] > contaxMid[2] + 15f);
        float contaxRange = luminance(apply(contax, 255, 255, 255))
                - luminance(apply(contax, 0, 0, 0));
        float sx70Range = luminance(apply(sx70, 255, 255, 255))
                - luminance(apply(sx70, 0, 0, 0));
        assertTrue("CONTAX contrast range stronger than SX-70: "
                + contaxRange + " vs " + sx70Range, contaxRange > sx70Range + 10f);
        assertTrue("SX-70 midtones remain milky cool pastel",
                sx70Mid[1] >= sx70Mid[0] && sx70Mid[2] >= sx70Mid[0]);
        assertNotEquals(0f, Math.abs(contaxMid[0] - sx70Mid[0]));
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

    private static float luminance(float[] rgb) {
        return 0.213f * rgb[0] + 0.715f * rgb[1] + 0.072f * rgb[2];
    }
}
