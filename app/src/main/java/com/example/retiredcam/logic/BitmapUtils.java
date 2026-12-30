package com.example.retiredcam.logic;

/**
 * Pure-Java bitmap decode sizing helper for subsampled JPEG decoding.
 */
public final class BitmapUtils {
    private BitmapUtils() {
    }

    /**
     * Chooses a power-of-two inSampleSize so the decoded longest edge is at most twice the target
     * output long edge (roughly 1.5x-2x target for large camera frames) while retaining detail.
     */
    public static int calculateInSampleSize(int sourceWidth, int sourceHeight, int targetLongEdge) {
        if (sourceWidth <= 0 || sourceHeight <= 0) {
            throw new IllegalArgumentException(
                    "Source dimensions must be positive: " + sourceWidth + "x" + sourceHeight);
        }
        if (targetLongEdge <= 0) {
            throw new IllegalArgumentException("targetLongEdge must be positive: " + targetLongEdge);
        }
        int maxSource = Math.max(sourceWidth, sourceHeight);
        int maxDecodedTarget = targetLongEdge * 2;
        int inSampleSize = 1;
        while (maxSource / inSampleSize > maxDecodedTarget) {
            inSampleSize *= 2;
        }
        return inSampleSize;
    }
}
