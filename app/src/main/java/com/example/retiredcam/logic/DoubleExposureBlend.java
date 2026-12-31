package com.example.retiredcam.logic;

/**
 * Scalar model for exposure-compensated double exposure. Both frames are underexposed by the same
 * linear gain before a SCREEN blend so static highlights keep color headroom instead of clipping.
 */
public final class DoubleExposureBlend {
    public static final float DOUBLE_EXPOSURE_GAIN = 0.68f;

    private DoubleExposureBlend() {
    }

    public static float blendChannel(float firstChannel, float secondChannel) {
        float first = clamp01(firstChannel) * DOUBLE_EXPOSURE_GAIN;
        float second = clamp01(secondChannel) * DOUBLE_EXPOSURE_GAIN;
        return clamp01(first + second - first * second);
    }

    private static float clamp01(float value) {
        if (value <= 0f) {
            return 0f;
        }
        if (value >= 1f) {
            return 1f;
        }
        return value;
    }
}
