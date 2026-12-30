package com.example.retiredcam.logic;

/**
 * Pure-Java bitmap decode sizing helper for subsampled JPEG decoding.
 */
public final class BitmapUtils {
    private BitmapUtils() {
    }

    /**
     * Chooses a power-of-two inSampleSize, doubling only while BOTH decoded dimensions stay at or
     * above the required source dimensions. Subsample size can therefore never drop below the
     * needed resolution for the 480P/720P/1080P output.
     */
    public static int calculateInSampleSize(int rawWidth, int rawHeight,
                                            int neededSrcWidth, int neededSrcHeight) {
        if (rawWidth <= 0 || rawHeight <= 0) {
            throw new IllegalArgumentException(
                    "Raw dimensions must be positive: " + rawWidth + "x" + rawHeight);
        }
        if (neededSrcWidth <= 0 || neededSrcHeight <= 0) {
            throw new IllegalArgumentException(
                    "Needed dimensions must be positive: " + neededSrcWidth + "x"
                            + neededSrcHeight);
        }
        int inSampleSize = 1;
        while (rawWidth / (inSampleSize * 2) >= neededSrcWidth
                && rawHeight / (inSampleSize * 2) >= neededSrcHeight) {
            inSampleSize *= 2;
        }
        return inSampleSize;
    }
}
