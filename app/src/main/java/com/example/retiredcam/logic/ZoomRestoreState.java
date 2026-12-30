package com.example.retiredcam.logic;

/**
 * Pure-Java helpers for the manual zoom target lifecycle: resolving the active lens target,
 * stepping through the manual focal cycle and deciding when CameraX session reopen must restore
 * the saved zoom ratio.
 */
public final class ZoomRestoreState {
    private ZoomRestoreState() {
    }

    public static int sanitizeRearTarget(int storedTargetMm, float nativeEquivalentMm) {
        if (storedTargetMm > 0 && Float.isFinite(storedTargetMm)) {
            return storedTargetMm;
        }
        return fallbackNativeTarget(nativeEquivalentMm);
    }

    public static int fallbackNativeTarget(float nativeEquivalentMm) {
        if (nativeEquivalentMm <= 0f || !Float.isFinite(nativeEquivalentMm)) {
            return Math.round(FocalLengthMapper.FALLBACK_NATIVE_EQUIVALENT_MM);
        }
        return Math.max(1, Math.round(nativeEquivalentMm));
    }

    /**
     * Rear lens restores its persisted target; front lens or fixed-lens fallback starts cleanly
     * at that lens's native equivalent focal length.
     */
    public static int targetForBoundLens(boolean rearLens, int savedRearTargetMm,
                                         float nativeEquivalentMm) {
        if (rearLens) {
            return sanitizeRearTarget(savedRearTargetMm, nativeEquivalentMm);
        }
        return fallbackNativeTarget(nativeEquivalentMm);
    }

    /**
     * Returns the next focal target in the manual cycle, wrapping to the first option. If the
     * current target is no longer reachable, the first reachable step is chosen.
     */
    public static int nextManualFocal(int currentTargetMm, int[] cycle) {
        if (cycle == null || cycle.length == 0) {
            return -1;
        }
        for (int i = 0; i < cycle.length; i++) {
            if (cycle[i] == currentTargetMm) {
                return cycle[(i + 1) % cycle.length];
            }
        }
        return cycle[0];
    }

    /**
     * Camera2 may reset zoom asynchronously while reopening the camera session after Gallery.
     * Re-apply only once CameraX reports a healthy OPEN state.
     */
    public static boolean shouldReapplyOnCameraState(boolean cameraOpen, boolean hasError) {
        return cameraOpen && !hasError;
    }

    public static float restoreRatio(int targetFocalMm, float nativeEquivalentMm,
                                     float minZoom, float maxZoom) {
        return FocalLengthMapper.zoomRatioForFocalLength(
                targetFocalMm, nativeEquivalentMm, minZoom, maxZoom);
    }
}
