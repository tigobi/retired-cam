package com.example.retiredcam.logic;

/**
 * Pure-Java working-size calculations for HELIOS 44 optical passes. Keeps the peripheral softness
 * buffer resolution-independent and cheap for 480P/720P/1080P camera and Photo Lab renders.
 */
public final class HeliosOptics {
    public static final int MAX_SOFTNESS_WORK_SIDE = 220;
    public static final int MIN_SOFTNESS_WORK_SIDE = 24;

    private HeliosOptics() {
    }

    /**
     * Returns a working bitmap size capped at 220px on the longest side and floored at 24px on
     * both sides, preserving the target aspect ratio for normal photo frames.
     */
    public static int[] softnessWorkingSize(int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException(
                    "Dimensions must be positive: " + width + "x" + height);
        }
        int longest = Math.max(width, height);
        double scale = Math.min(1.0, (double) MAX_SOFTNESS_WORK_SIDE / longest);
        int workWidth = clamp((int) Math.round(width * scale));
        int workHeight = clamp((int) Math.round(height * scale));
        return new int[]{workWidth, workHeight};
    }

    private static int clamp(int value) {
        return Math.max(MIN_SOFTNESS_WORK_SIDE, Math.min(MAX_SOFTNESS_WORK_SIDE, value));
    }
}
