package com.example.retiredcam.logic;

import java.util.Objects;

/**
 * Pure geometry for the ½ diptych. Portrait halves stack side-by-side into a landscape pair;
 * landscape halves stack vertically into a portrait pair. Every slot and divider is even-pixel.
 */
public final class HalfFrameLayout {
    private static final int MIN_DIVIDER_PX = 8;
    private static final float DIVIDER_RATIO = 0.035f;

    private final int halfWidth;
    private final int halfHeight;
    private final int dividerPx;
    private final int outputWidth;
    private final int outputHeight;
    private final boolean landscape;

    private HalfFrameLayout(int halfWidth, int halfHeight, int dividerPx,
                            int outputWidth, int outputHeight, boolean landscape) {
        this.halfWidth = halfWidth;
        this.halfHeight = halfHeight;
        this.dividerPx = dividerPx;
        this.outputWidth = outputWidth;
        this.outputHeight = outputHeight;
        this.landscape = landscape;
    }

    public static HalfFrameLayout forPreset(ResolutionPreset preset, boolean landscape) {
        Objects.requireNonNull(preset, "preset");
        int shortSide = preset.getLandscapeHeight();
        if (landscape) {
            int halfWidth = roundToEven(shortSide);
            int halfHeight = roundToEven(halfWidth * 3.0 / 4.0);
            int divider = evenDivider(Math.max(
                    MIN_DIVIDER_PX, Math.round(halfHeight * DIVIDER_RATIO)));
            return new HalfFrameLayout(halfWidth, halfHeight, divider,
                    halfWidth, halfHeight * 2 + divider, true);
        }
        int halfHeight = roundToEven(shortSide);
        int halfWidth = roundToEven(halfHeight * 3.0 / 4.0);
        int divider = evenDivider(Math.max(
                MIN_DIVIDER_PX, Math.round(halfWidth * DIVIDER_RATIO)));
        return new HalfFrameLayout(halfWidth, halfHeight, divider,
                halfWidth * 2 + divider, halfHeight, false);
    }

    public int getHalfWidth() {
        return halfWidth;
    }

    public int getHalfHeight() {
        return halfHeight;
    }

    public int getDividerWidth() {
        return dividerPx;
    }

    public int getDividerHeight() {
        return dividerPx;
    }

    public int getOutputWidth() {
        return outputWidth;
    }

    public int getOutputHeight() {
        return outputHeight;
    }

    public boolean isLandscape() {
        return landscape;
    }

    public int getSecondHalfLeft() {
        return landscape ? 0 : halfWidth + dividerPx;
    }

    public int getSecondHalfTop() {
        return landscape ? halfHeight + dividerPx : 0;
    }

    /**
     * Center-crops any source (including an opposite-orientation Half 2) full-bleed into a slot.
     */
    public CropMath.CropRect slotCrop(int sourceWidth, int sourceHeight) {
        return centerCrop(sourceWidth, sourceHeight, halfWidth, halfHeight);
    }

    public static CropMath.CropRect centerCrop(int sourceWidth, int sourceHeight,
                                               int targetWidth, int targetHeight) {
        if (sourceWidth <= 0 || sourceHeight <= 0 || targetWidth <= 0 || targetHeight <= 0) {
            throw new IllegalArgumentException("Dimensions must be positive");
        }
        long sw = sourceWidth;
        long sh = sourceHeight;
        long tw = targetWidth;
        long th = targetHeight;
        int cropWidth;
        int cropHeight;
        if (sw * th >= sh * tw) {
            cropHeight = sourceHeight;
            cropWidth = (int) Math.max(1L, sh * tw / th);
            if (cropWidth > sourceWidth) {
                cropWidth = sourceWidth;
            }
        } else {
            cropWidth = sourceWidth;
            cropHeight = (int) Math.max(1L, sw * th / tw);
            if (cropHeight > sourceHeight) {
                cropHeight = sourceHeight;
            }
        }
        int left = (sourceWidth - cropWidth) / 2;
        int top = (sourceHeight - cropHeight) / 2;
        return new CropMath.CropRect(left, top, cropWidth, cropHeight);
    }

    private static int roundToEven(double value) {
        int half = (int) Math.round(value * 0.5d);
        return Math.max(2, half * 2);
    }

    private static int evenDivider(int value) {
        int even = (value & 1) == 0 ? value : value + 1;
        return Math.max(MIN_DIVIDER_PX, even);
    }
}
