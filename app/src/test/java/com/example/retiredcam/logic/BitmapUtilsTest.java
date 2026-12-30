package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BitmapUtilsTest {

    @Test
    public void neverDropsBelowNeededSourceDimensions() {
        int[][] targets = {
                {640, 480}, {640, 360}, {640, 640},
                {960, 720}, {960, 540}, {960, 960},
                {1440, 1080}, {1440, 810}, {1920, 1440}
        };
        int[][] sources = {
                {1600, 1200}, {3000, 2250}, {4000, 3000}, {4032, 3024}, {5760, 4320}
        };
        for (int[] target : targets) {
            for (int[] source : sources) {
                if (source[0] < target[0] || source[1] < target[1]) {
                    continue;
                }
                int sample = BitmapUtils.calculateInSampleSize(
                        source[0], source[1], target[0], target[1]);
                assertTrue("Power of two", sample > 0 && (sample & (sample - 1)) == 0);
                assertTrue("Width retained", source[0] / sample >= target[0]);
                assertTrue("Height retained", source[1] / sample >= target[1]);
                assertFalse("Should not have doubled further",
                        source[0] / (sample * 2) >= target[0]
                                && source[1] / (sample * 2) >= target[1]);
            }
        }
    }

    @Test
    public void retainsSharpnessWhenEitherDimensionWouldFallShort() {
        // Old longest-edge logic returned 2 here, halving the 961px height to 480px and losing
        // detail needed for a 640x640 crop.
        assertEquals(1, BitmapUtils.calculateInSampleSize(1281, 961, 640, 640));
        assertEquals(1, BitmapUtils.calculateInSampleSize(1280, 960, 640, 640));
        assertEquals(2, BitmapUtils.calculateInSampleSize(1280, 960, 640, 480));
        assertEquals(2, BitmapUtils.calculateInSampleSize(2560, 1800, 640, 480));
        assertEquals(2, BitmapUtils.calculateInSampleSize(2561, 1800, 640, 480));
        assertEquals(4, BitmapUtils.calculateInSampleSize(2560, 1920, 640, 480));
        assertEquals(4, BitmapUtils.calculateInSampleSize(5762, 4321, 1440, 1080));
        assertEquals(4, BitmapUtils.calculateInSampleSize(5760, 4320, 1440, 1080));
        assertEquals(8, BitmapUtils.calculateInSampleSize(12000, 9000, 960, 720));
    }

    @Test
    public void smallFramesAreNotSubsampled() {
        assertEquals(1, BitmapUtils.calculateInSampleSize(640, 480, 640, 480));
        assertEquals(1, BitmapUtils.calculateInSampleSize(500, 400, 640, 480));
        assertEquals(2, BitmapUtils.calculateInSampleSize(4000, 3000, 1920, 1440));
    }

    @Test
    public void rejectsInvalidDimensions() {
        assertThrows(IllegalArgumentException.class,
                () -> BitmapUtils.calculateInSampleSize(0, 480, 640, 480));
        assertThrows(IllegalArgumentException.class,
                () -> BitmapUtils.calculateInSampleSize(640, -1, 640, 480));
        assertThrows(IllegalArgumentException.class,
                () -> BitmapUtils.calculateInSampleSize(640, 480, 0, 480));
        assertThrows(IllegalArgumentException.class,
                () -> BitmapUtils.calculateInSampleSize(640, 480, 640, -1));
    }
}
