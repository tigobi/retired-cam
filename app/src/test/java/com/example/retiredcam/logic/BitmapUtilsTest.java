package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BitmapUtilsTest {

    @Test
    public void keepsDecodedLongEdgeWithinTwoTimesTargetForAllPresets() {
        int[] targets = {640, 960, 1440};
        int[] sources = {1600, 3000, 4000, 4032, 5760};
        for (int target : targets) {
            for (int source : sources) {
                int sample = BitmapUtils.calculateInSampleSize(source, source * 3 / 4, target);
                assertTrue("Power of two", sample > 0 && (sample & (sample - 1)) == 0);
                int decodedLongEdge = source / sample;
                assertTrue("Not over 2x target: " + decodedLongEdge + " vs " + target,
                        decodedLongEdge <= target * 2);
                assertTrue("Retains usable detail: " + decodedLongEdge + " vs " + target,
                        decodedLongEdge >= target);
            }
        }
    }

    @Test
    public void returnsOneForSmallFramesAndExactTwoTimesBoundary() {
        assertEquals(1, BitmapUtils.calculateInSampleSize(640, 480, 640));
        assertEquals(1, BitmapUtils.calculateInSampleSize(1280, 960, 640));
        assertEquals(2, BitmapUtils.calculateInSampleSize(1281, 961, 640));
        assertEquals(2, BitmapUtils.calculateInSampleSize(4000, 3000, 1440));
        assertEquals(4, BitmapUtils.calculateInSampleSize(5762, 4321, 1440));
        assertEquals(8, BitmapUtils.calculateInSampleSize(12000, 9000, 960));
    }

    @Test
    public void ignoresOrientationAndUsesLongestEdge() {
        assertEquals(BitmapUtils.calculateInSampleSize(3000, 4000, 960),
                BitmapUtils.calculateInSampleSize(4000, 3000, 960));
    }

    @Test
    public void rejectsInvalidDimensions() {
        assertThrows(IllegalArgumentException.class,
                () -> BitmapUtils.calculateInSampleSize(0, 480, 640));
        assertThrows(IllegalArgumentException.class,
                () -> BitmapUtils.calculateInSampleSize(640, -1, 640));
        assertThrows(IllegalArgumentException.class,
                () -> BitmapUtils.calculateInSampleSize(640, 480, 0));
    }
}
