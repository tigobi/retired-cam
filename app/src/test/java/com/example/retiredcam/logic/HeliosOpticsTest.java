package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HeliosOpticsTest {

    @Test
    public void softnessBufferStaysWithinFixedCapForAllPresetsAndOrientations() {
        int[][] frames = {
                {360, 480}, {480, 360},
                {540, 720}, {720, 540},
                {810, 1080}, {1080, 810},
                {640, 480}, {480, 640},
                {960, 720}, {720, 960},
                {1440, 1080}, {1080, 1440},
                {1080, 1080}
        };
        for (int[] frame : frames) {
            int[] work = HeliosOptics.softnessWorkingSize(frame[0], frame[1]);
            String label = frame[0] + "x" + frame[1];
            assertTrue(label + " width cap", work[0] <= 220);
            assertTrue(label + " height cap", work[1] <= 220);
            assertTrue(label + " min width", work[0] >= 24);
            assertTrue(label + " min height", work[1] >= 24);
            double sourceRatio = (double) frame[0] / frame[1];
            double workRatio = (double) work[0] / work[1];
            assertEquals(label + " aspect", sourceRatio, workRatio, 0.03);
        }
    }

    @Test
    public void longestSideHitsExactCapForLargeFrames() {
        int[] landscape = HeliosOptics.softnessWorkingSize(1440, 1080);
        assertEquals(220, landscape[0]);
        assertEquals(165, landscape[1]);
        int[] portrait = HeliosOptics.softnessWorkingSize(1080, 1440);
        assertEquals(165, portrait[0]);
        assertEquals(220, portrait[1]);
    }

    @Test
    public void tinyFramesRespectMinimumAndInvalidDimensionsThrow() {
        int[] tiny = HeliosOptics.softnessWorkingSize(10, 10);
        assertEquals(24, tiny[0]);
        assertEquals(24, tiny[1]);
        assertThrows(IllegalArgumentException.class,
                () -> HeliosOptics.softnessWorkingSize(0, 480));
        assertThrows(IllegalArgumentException.class,
                () -> HeliosOptics.softnessWorkingSize(480, -1));
    }
}
