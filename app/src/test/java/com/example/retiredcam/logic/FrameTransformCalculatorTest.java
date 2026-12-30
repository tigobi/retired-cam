package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FrameTransformCalculatorTest {
    private static final float TOLERANCE = 0.05f;

    @Test
    public void mappedCornersFullyCoverOutputForEveryRotationAspectAndPreset() {
        int[][] rawSizes = {
                {4032, 3024},
                {3000, 4000}
        };
        int[] rotations = {0, 90, 180, 270};
        for (int[] raw : rawSizes) {
            for (int rotation : rotations) {
                for (CameraAspectRatio aspect : CameraAspectRatio.values()) {
                    for (ResolutionPreset preset : ResolutionPreset.values()) {
                        for (boolean mirror : new boolean[]{false, true}) {
                            assertCovers(raw[0], raw[1], rotation, aspect, preset, mirror);
                        }
                    }
                }
            }
        }
    }

    private static void assertCovers(int rawWidth, int rawHeight, int rotation,
                                     CameraAspectRatio aspect, ResolutionPreset preset,
                                     boolean mirror) {
        FrameTransformCalculator.Transform transform =
                FrameTransformCalculator.calculate(rawWidth, rawHeight, rotation, aspect, preset,
                        mirror);
        int outW = transform.getOutputWidth();
        int outH = transform.getOutputHeight();
        String label = rawWidth + "x" + rawHeight + " rot=" + rotation + " aspect=" + aspect
                + " preset=" + preset + " mirror=" + mirror;

        assertTrue(label + " output width positive/even", outW > 0 && outW % 2 == 0);
        assertTrue(label + " output height positive/even", outH > 0 && outH % 2 == 0);
        assertTrue(label + " crop positive",
                transform.getCropWidth() > 0 && transform.getCropHeight() > 0);

        float[][] corners = {
                transform.mapPoint(0f, 0f),
                transform.mapPoint(rawWidth, 0f),
                transform.mapPoint(rawWidth, rawHeight),
                transform.mapPoint(0f, rawHeight)
        };
        float minX = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        for (float[] corner : corners) {
            minX = Math.min(minX, corner[0]);
            maxX = Math.max(maxX, corner[0]);
            minY = Math.min(minY, corner[1]);
            maxY = Math.max(maxY, corner[1]);
        }
        // Every output corner must be covered by the mapped raw frame: no black bars.
        assertTrue(label + " left uncovered: minX=" + minX, minX <= TOLERANCE);
        assertTrue(label + " top uncovered: minY=" + minY, minY <= TOLERANCE);
        assertTrue(label + " right uncovered: maxX=" + maxX + " outW=" + outW,
                maxX >= outW - TOLERANCE);
        assertTrue(label + " bottom uncovered: maxY=" + maxY + " outH=" + outH,
                maxY >= outH - TOLERANCE);

        // Full-bleed cover is tight on at least one axis (zero uncovered margin; even-pixel
        // output rounding may leave a sub-pixel overshoot).
        float horizontalOvershoot = Math.max(-minX, maxX - outW);
        float verticalOvershoot = Math.max(-minY, maxY - outH);
        assertTrue(label + " leaves uncovered margin", Math.min(horizontalOvershoot,
                verticalOvershoot) <= 1f);

        float[] center = transform.mapPoint(rawWidth * 0.5f, rawHeight * 0.5f);
        assertEquals(label + " center X", outW * 0.5f, center[0], TOLERANCE);
        assertEquals(label + " center Y", outH * 0.5f, center[1], TOLERANCE);
    }

    @Test
    public void outputDimensionsMatchCropAspectRoundedToEvenPixels() {
        FrameTransformCalculator.Transform landscape =
                FrameTransformCalculator.calculate(4032, 3024, 0,
                        CameraAspectRatio.RATIO_3_2, ResolutionPreset.P1080, false);
        assertEquals(1440, landscape.getOutputWidth());
        assertEquals(960, landscape.getOutputHeight());

        FrameTransformCalculator.Transform portrait =
                FrameTransformCalculator.calculate(4032, 3024, 90,
                        CameraAspectRatio.RATIO_3_2, ResolutionPreset.P1080, false);
        assertEquals(960, portrait.getOutputWidth());
        assertEquals(1440, portrait.getOutputHeight());

        FrameTransformCalculator.Transform square =
                FrameTransformCalculator.calculate(4032, 3024, 0,
                        CameraAspectRatio.RATIO_1_1, ResolutionPreset.P720, false);
        assertEquals(960, square.getOutputWidth());
        assertEquals(960, square.getOutputHeight());

        FrameTransformCalculator.Transform fourThree =
                FrameTransformCalculator.calculate(4032, 3024, 0,
                        CameraAspectRatio.RATIO_4_3, ResolutionPreset.P480, false);
        assertEquals(640, fourThree.getOutputWidth());
        assertEquals(480, fourThree.getOutputHeight());
    }
}
