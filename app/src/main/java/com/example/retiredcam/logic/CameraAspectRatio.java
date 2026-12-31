package com.example.retiredcam.logic;

/**
 * Selectable camera aspect ratios with orientation-aware centered crop math.
 */
public enum CameraAspectRatio {
    RATIO_4_3(4, 3, "4:3"),
    RATIO_3_2(3, 2, "3:2"),
    RATIO_1_1(1, 1, "1:1"),
    HALF_FRAME(4, 3, "½");

    private final int longSide;
    private final int shortSide;
    private final String label;

    CameraAspectRatio(int longSide, int shortSide, String label) {
        this.longSide = longSide;
        this.shortSide = shortSide;
        this.label = label;
    }

    public int getLongSide() {
        return longSide;
    }

    public int getShortSide() {
        return shortSide;
    }

    public String getLabel() {
        return label;
    }

    public CameraAspectRatio next() {
        CameraAspectRatio[] values = values();
        return values[(ordinal() + 1) % values.length];
    }

    public boolean isHalfFrame() {
        return this == HALF_FRAME;
    }

    public static CameraAspectRatio fromStoredName(String name) {
        if (name != null) {
            for (CameraAspectRatio ratio : values()) {
                if (ratio.name().equals(name)) {
                    return ratio;
                }
            }
        }
        return RATIO_4_3;
    }

    /**
     * Largest centered integer-pixel crop with this aspect ratio. Landscape sources use
     * long:short; portrait sources use short:long so the crop stays upright.
     */
    public CropMath.CropRect centerCrop(int sourceWidth, int sourceHeight) {
        return centerCrop(sourceWidth, sourceHeight, sourceWidth > sourceHeight);
    }

    public CropMath.CropRect centerCrop(int sourceWidth, int sourceHeight, boolean landscape) {
        if (sourceWidth <= 0 || sourceHeight <= 0) {
            throw new IllegalArgumentException(
                    "Dimensions must be positive: " + sourceWidth + "x" + sourceHeight);
        }
        long sw = sourceWidth;
        long sh = sourceHeight;
        long targetLong = longSide;
        long targetShort = shortSide;
        long targetW = landscape ? targetLong : targetShort;
        long targetH = landscape ? targetShort : targetLong;

        int cropWidth;
        int cropHeight;
        if (sw * targetH >= sh * targetW) {
            cropHeight = sourceHeight;
            cropWidth = (int) Math.max(1L, sh * targetW / targetH);
            if (cropWidth > sourceWidth) {
                cropWidth = sourceWidth;
            }
        } else {
            cropWidth = sourceWidth;
            cropHeight = (int) Math.max(1L, sw * targetH / targetW);
            if (cropHeight > sourceHeight) {
                cropHeight = sourceHeight;
            }
        }
        int left = (sourceWidth - cropWidth) / 2;
        int top = (sourceHeight - cropHeight) / 2;
        return new CropMath.CropRect(left, top, cropWidth, cropHeight);
    }

    /**
     * Output dimensions for the selected resolution preset, preserving orientation and ratio.
     */
    public CropMath.Dimensions targetDimensions(boolean landscape, ResolutionPreset preset) {
        if (preset == null) {
            throw new IllegalArgumentException("preset must not be null");
        }
        int longEdge = preset.getPortraitHeight();
        int shortEdge = Math.max(1, longEdge * shortSide / longSide);
        if (landscape) {
            return new CropMath.Dimensions(longEdge, shortEdge);
        }
        return new CropMath.Dimensions(shortEdge, longEdge);
    }
}
