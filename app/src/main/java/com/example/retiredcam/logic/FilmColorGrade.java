package com.example.retiredcam.logic;

/**
 * Shared pure-Java 4x5 ColorMatrix coefficients for film render output and live viewfinder
 * preview parity. Optical effects (vignette, grain, bloom, stamp) remain separate passes.
 */
public final class FilmColorGrade {
    private FilmColorGrade() {
    }

    /**
     * Base capture ColorMatrix for the single-pass frame render. HOLGA 2x keeps its dedicated
     * in-place cross-process grade, so the capture matrix is identity there.
     */
    public static float[] captureMatrix(FilmStyle style) {
        if (style == FilmStyle.HOLGA_2X) {
            return build(1f, 1f, 1f, 1f, 1f, 128f * 0f, 0f, 0f);
        }
        return colorMatrix(style);
    }

    /**
     * Live preview ColorMatrix. Matches capture coloring for every film look while preserving the
     * established HOLGA preview cross-process approximation.
     */
    public static float[] previewMatrix(FilmStyle style) {
        if (style == FilmStyle.HOLGA_2X) {
            float contrast = 1.16f;
            float baseOffset = 128f * (1f - contrast);
            return build(1.10f, 1.02f, 0.88f, 1.22f, contrast,
                    baseOffset + 0.015f * 255f,
                    baseOffset + 0.015f * 255f,
                    baseOffset + 0.005f * 255f);
        }
        return colorMatrix(style);
    }

    private static float[] colorMatrix(FilmStyle style) {
        switch (style) {
            case EXP_98: {
                // Bold expired 90s film: magenta/violet shift with truly lifted plum shadows.
                return build(1.16f, 0.84f, 1.10f, 1.08f, 1.12f,
                        14f, 2f, 24f);
            }
            case CONTAX_T2: {
                // Punchy Kodak Gold: deep crisp blacks (-4 toe), warm golden highlights.
                float contrast = 1.16f;
                float baseOffset = 128f * (1f - contrast) - 4f;
                return build(1.07f, 1.00f, 0.84f, 1.12f, contrast,
                        baseOffset, baseOffset, baseOffset);
            }
            case POLAROID_SX70: {
                // Faded mint-cream instant film: low contrast, pastel color, cool lifted shadows.
                float contrast = 0.86f;
                float baseOffset = 128f * (1f - contrast);
                return build(1.00f, 1.00f, 1.00f, 0.80f, contrast,
                        baseOffset + 14f, baseOffset + 28f, baseOffset + 26f);
            }
            case CINE_800T: {
                float contrast = 1.18f;
                float baseOffset = 128f * (1f - contrast);
                return build(1.04f, 1.01f, 0.94f, 1.08f, contrast,
                        baseOffset,
                        baseOffset + 0.025f * 255f,
                        baseOffset + 0.065f * 255f);
            }
            case CCD_2005: {
                float contrast = 1.20f;
                float baseOffset = 128f * (1f - contrast);
                return build(1.06f, 1.02f, 1.07f, 1.24f, contrast,
                        baseOffset + 0.010f * 255f,
                        baseOffset + 0.025f * 255f,
                        baseOffset + 0.045f * 255f);
            }
            case HOLGA_2X:
            default:
                return build(1f, 1f, 1f, 1f, 1f, 0f, 0f, 0f);
        }
    }

    private static float[] build(float rGain, float gGain, float bGain,
                                 float saturation, float contrast,
                                 float offsetR, float offsetG, float offsetB) {
        float lr = 0.213f;
        float lg = 0.715f;
        float lb = 0.072f;
        float a = lr * (1f - saturation);
        float b = lg * (1f - saturation);
        float c = lb * (1f - saturation);
        return new float[]{
                contrast * rGain * (a + saturation), contrast * rGain * b,
                contrast * rGain * c, 0f, offsetR,
                contrast * gGain * a, contrast * gGain * (b + saturation),
                contrast * gGain * c, 0f, offsetG,
                contrast * bGain * a, contrast * bGain * b,
                contrast * bGain * (c + saturation), 0f, offsetB,
                0f, 0f, 0f, 1f, 0f
        };
    }
}
