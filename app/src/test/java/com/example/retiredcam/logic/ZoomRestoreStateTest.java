package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ZoomRestoreStateTest {

    @Test
    public void rearLensRestoresPersistedTargetWhileFrontResetsToNative() {
        assertEquals(50, ZoomRestoreState.targetForBoundLens(true, 50, 24.3f));
        assertEquals(35, ZoomRestoreState.targetForBoundLens(true, 35, 24.3f));
        assertEquals(24, ZoomRestoreState.targetForBoundLens(false, 50, 24.3f));
        assertEquals(31, ZoomRestoreState.targetForBoundLens(false, 50, 31.2f));
    }

    @Test
    public void invalidStoredRearTargetFallsBackToRoundedNativeEquivalent() {
        assertEquals(24, ZoomRestoreState.sanitizeRearTarget(0, 24.3f));
        assertEquals(24, ZoomRestoreState.sanitizeRearTarget(-50, 24.3f));
        assertEquals(24, ZoomRestoreState.fallbackNativeTarget(0f));
        assertEquals(24, ZoomRestoreState.fallbackNativeTarget(Float.NaN));
        assertEquals(50, ZoomRestoreState.sanitizeRearTarget(50, 24.3f));
    }

    @Test
    public void manualTargetCyclingWrapsAndRecoversFromUnreachableTarget() {
        int[] cycle = {24, 35, 50};
        assertEquals(35, ZoomRestoreState.nextManualFocal(24, cycle));
        assertEquals(50, ZoomRestoreState.nextManualFocal(35, cycle));
        assertEquals(24, ZoomRestoreState.nextManualFocal(50, cycle));
        assertEquals(24, ZoomRestoreState.nextManualFocal(99, cycle));
        assertEquals(-1, ZoomRestoreState.nextManualFocal(24, new int[0]));
        assertEquals(-1, ZoomRestoreState.nextManualFocal(24, null));
    }

    @Test
    public void reapplyOnlyWhenCameraReportsHealthyOpenState() {
        assertTrue(ZoomRestoreState.shouldReapplyOnCameraState(true, false));
        assertFalse("Opening/closing must not reapply", ZoomRestoreState.shouldReapplyOnCameraState(false, false));
        assertFalse("OPEN with error must not reapply", ZoomRestoreState.shouldReapplyOnCameraState(true, true));
        assertFalse(ZoomRestoreState.shouldReapplyOnCameraState(false, true));
    }

    @Test
    public void restoreRatioMatchesSavedTargetWithinZoomRange() {
        assertEquals(50f / 24f,
                ZoomRestoreState.restoreRatio(50, 24f, 1f, 8f), 0.001f);
        assertEquals(1f,
                ZoomRestoreState.restoreRatio(24, 24.3f, 1f, 8f), 0.001f);
        assertEquals(8f,
                ZoomRestoreState.restoreRatio(200, 24f, 1f, 8f), 0.001f);
        assertEquals(1f,
                ZoomRestoreState.restoreRatio(10, 24f, 1f, 8f), 0.001f);
    }
}
