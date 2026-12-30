package com.example.retiredcam.logic;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class FocalLengthMapperTest {
    private static final float EPSILON = 0.01f;

    @Test
    public void computesNativeEquivalentFromStandardPhoneSensor() {
        float nativeEq = FocalLengthMapper.nativeEquivalentFocalLength(6.4f, 4.8f, 4.44f);
        assertEquals(24.0f, nativeEq, 0.1f);

        assertEquals(28f / nativeEq,
                FocalLengthMapper.zoomRatioForFocalLength(28f, nativeEq, 0.5f, 10f), EPSILON);
        assertEquals(35f / nativeEq,
                FocalLengthMapper.zoomRatioForFocalLength(35f, nativeEq, 0.5f, 10f), EPSILON);
        assertEquals(50f / nativeEq,
                FocalLengthMapper.zoomRatioForFocalLength(50f, nativeEq, 0.5f, 10f), EPSILON);
        assertEquals(40, FocalLengthMapper.effectiveFocalLengthMm(nativeEq, 40f / nativeEq));
    }

    @Test
    public void invalidOrOutOfRangeMetadataFallsBackTo24mm() {
        assertEquals(24f, FocalLengthMapper.nativeEquivalentFocalLength(0f, 4.8f, 4.44f), EPSILON);
        assertEquals(24f, FocalLengthMapper.nativeEquivalentFocalLength(6.4f, -1f, 4.44f), EPSILON);
        assertEquals(24f, FocalLengthMapper.nativeEquivalentFocalLength(6.4f, 4.8f, 0f), EPSILON);
        assertEquals(24f, FocalLengthMapper.nativeEquivalentFocalLength(1000f, 1000f, 4.44f), EPSILON);
        assertEquals(24f, FocalLengthMapper.nativeEquivalentFocalLength(0.1f, 0.1f, 100f), EPSILON);
    }

    @Test
    public void zoomRatiosClampToCameraRangeIncludingFixedLens() {
        assertEquals(2.0f,
                FocalLengthMapper.zoomRatioForFocalLength(50f, 24f, 1f, 2f), EPSILON);
        assertEquals(1.0f,
                FocalLengthMapper.zoomRatioForFocalLength(28f, 24f, 1f, 1f), EPSILON);
        assertEquals(1.5f,
                FocalLengthMapper.zoomRatioForFocalLength(10f, 24f, 1.5f, 4f), EPSILON);
        assertEquals(24, FocalLengthMapper.effectiveFocalLengthMm(24f, 1f));
        assertEquals(48, FocalLengthMapper.effectiveFocalLengthMm(24f, 2f));
    }

    @Test
    public void manualCycleIsNativeThen35Then50SkippingDuplicatesAndUnreachableSteps() {
        assertArrayEquals(new int[]{24, 35, 50},
                FocalLengthMapper.buildManualFocalCycle(24f, 1f, 8f));
        assertArrayEquals(new int[]{24, 35},
                FocalLengthMapper.buildManualFocalCycle(24f, 1f, 1.8f));
        assertArrayEquals(new int[]{24},
                FocalLengthMapper.buildManualFocalCycle(24f, 1f, 1.2f));
        assertArrayEquals(new int[]{35, 50},
                FocalLengthMapper.buildManualFocalCycle(35f, 1f, 3f));
        assertArrayEquals(new int[]{50},
                FocalLengthMapper.buildManualFocalCycle(50f, 1f, 3f));
        assertArrayEquals(new int[]{50, 35},
                FocalLengthMapper.buildManualFocalCycle(50f, 0.5f, 3f));
        assertArrayEquals(new int[]{24, 50},
                FocalLengthMapper.buildManualFocalCycle(24f, 1.9f, 3f));
        assertArrayEquals(new int[0],
                FocalLengthMapper.buildManualFocalCycle(0f, 1f, 2f));
        assertArrayEquals(new int[0],
                FocalLengthMapper.buildManualFocalCycle(24f, 2f, 1f));
    }
}
