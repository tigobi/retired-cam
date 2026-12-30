package com.example.retiredcam.logic;

/**
 * Highlight bloom / halation profile for the optical post-processing pass.
 */
public enum HighlightBloomStyle {
    NONE(0x00000000, 255, 0f, Mode.NONE),
    WARM_PRO_MIST(0xFFFFE2B8, 196, 0.36f, Mode.WIDE),
    INSTANT_GLOW(0xFFFFF5DD, 190, 0.30f, Mode.WIDE),
    RED_HALATION(0xFFFF2812, 182, 0.65f, Mode.DUAL_LAYER),
    CCD_SPECULAR(0xFFE6F2FF, 202, 0.42f, Mode.TIGHT),
    EXPIRED_MAGENTA(0xFFFF78B8, 188, 0.48f, Mode.WIDE);

    public enum Mode {
        NONE,
        TIGHT,
        WIDE,
        DUAL_LAYER
    }

    private final int tintColor;
    private final int threshold;
    private final float alpha;
    private final Mode mode;

    HighlightBloomStyle(int tintColor, int threshold, float alpha, Mode mode) {
        this.tintColor = tintColor;
        this.threshold = threshold;
        this.alpha = alpha;
        this.mode = mode;
    }

    public int getTintColor() {
        return tintColor;
    }

    public int getThreshold() {
        return threshold;
    }

    public float getAlpha() {
        return alpha;
    }

    public Mode getMode() {
        return mode;
    }
}
