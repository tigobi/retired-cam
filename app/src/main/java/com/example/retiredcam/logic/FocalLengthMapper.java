package com.example.retiredcam.logic;

/**
 * Pure-Java focal-length conversion and zoom mapping. All Camera2 metadata enters as plain mm
 * values so the math core stays unit-testable without Android framework dependencies.
 */
public final class FocalLengthMapper {
    public static final float FULL_FRAME_DIAGONAL_MM = 43.2666f;
    public static final float FALLBACK_NATIVE_EQUIVALENT_MM = 24.0f;
    public static final float MIN_NATIVE_EQUIVALENT_MM = 14.0f;
    public static final float MAX_NATIVE_EQUIVALENT_MM = 45.0f;
    private static final int[] STANDARD_FOCAL_STEPS_MM = {28, 35, 40, 50};

    private FocalLengthMapper() {
    }

    /**
     * Computes 35mm-equivalent focal length from physical sensor dimensions and lens focal length.
     * Invalid or out-of-range metadata falls back to 24mm.
     */
    public static float nativeEquivalentFocalLength(float sensorWidthMm, float sensorHeightMm,
                                                    float lensFocalLengthMm) {
        if (sensorWidthMm <= 0f || sensorHeightMm <= 0f || lensFocalLengthMm <= 0f) {
            return FALLBACK_NATIVE_EQUIVALENT_MM;
        }
        double diagonal = Math.sqrt((double) sensorWidthMm * sensorWidthMm
                + (double) sensorHeightMm * sensorHeightMm);
        if (diagonal <= 0d) {
            return FALLBACK_NATIVE_EQUIVALENT_MM;
        }
        float equivalent = (float) (lensFocalLengthMm * FULL_FRAME_DIAGONAL_MM / diagonal);
        if (!Float.isFinite(equivalent)
                || equivalent < MIN_NATIVE_EQUIVALENT_MM
                || equivalent > MAX_NATIVE_EQUIVALENT_MM) {
            return FALLBACK_NATIVE_EQUIVALENT_MM;
        }
        return equivalent;
    }

    /**
     * Maps a desired 35mm-equivalent focal length to a CameraX zoom ratio clamped to its range.
     */
    public static float zoomRatioForFocalLength(float targetFocalMm, float nativeEquivalentMm,
                                                float minZoom, float maxZoom) {
        if (targetFocalMm <= 0f || nativeEquivalentMm <= 0f) {
            return Math.max(minZoom, Math.min(maxZoom, 1.0f));
        }
        float ratio = targetFocalMm / nativeEquivalentMm;
        return Math.max(minZoom, Math.min(maxZoom, ratio));
    }

    /**
     * Converts the applied zoom ratio back to rounded 35mm-equivalent focal length.
     */
    public static int effectiveFocalLengthMm(float nativeEquivalentMm, float appliedZoomRatio) {
        if (nativeEquivalentMm <= 0f || appliedZoomRatio <= 0f) {
            return Math.round(FALLBACK_NATIVE_EQUIVALENT_MM);
        }
        return Math.round(nativeEquivalentMm * appliedZoomRatio);
    }

    /**
     * Builds the manual HUD cycle: [base/native, 28, 35, 40, 50], removing duplicates and
     * values that cannot be reached inside the camera's zoom range.
     */
    public static int[] buildManualFocalCycle(int baseFocalMm, float nativeEquivalentMm,
                                              float minZoom, float maxZoom) {
        int[] candidates = {baseFocalMm, STANDARD_FOCAL_STEPS_MM[0], STANDARD_FOCAL_STEPS_MM[1],
                STANDARD_FOCAL_STEPS_MM[2], STANDARD_FOCAL_STEPS_MM[3]};
        int[] result = new int[candidates.length];
        int count = 0;
        if (nativeEquivalentMm <= 0f || minZoom <= 0f || maxZoom < minZoom) {
            return new int[0];
        }
        for (int candidate : candidates) {
            if (candidate <= 0 || contains(result, count, candidate)) {
                continue;
            }
            float zoom = candidate / nativeEquivalentMm;
            if (zoom + 0.001f < minZoom || zoom - 0.001f > maxZoom) {
                continue;
            }
            result[count++] = candidate;
        }
        int[] trimmed = new int[count];
        System.arraycopy(result, 0, trimmed, 0, count);
        return trimmed;
    }

    private static boolean contains(int[] values, int count, int target) {
        for (int i = 0; i < count; i++) {
            if (values[i] == target) {
                return true;
            }
        }
        return false;
    }
}
