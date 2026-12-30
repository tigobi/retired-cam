package com.example.retiredcam.logic;

import java.util.Objects;

/**
 * Pure-Java full-bleed frame transform calculation used by the single-pass Canvas draw in
 * FilmProcessor. The raw frame is centered, rotated, scaled with a cover (max) factor so no
 * letterbox or pillarbox bars can appear, and centered in the output bitmap.
 */
public final class FrameTransformCalculator {
    private FrameTransformCalculator() {
    }

    public static Transform calculate(int rawWidth, int rawHeight, int rotationDegrees,
                                      CameraAspectRatio aspectRatio, ResolutionPreset preset,
                                      boolean mirrorHorizontally) {
        if (rawWidth <= 0 || rawHeight <= 0) {
            throw new IllegalArgumentException(
                    "Raw dimensions must be positive: " + rawWidth + "x" + rawHeight);
        }
        Objects.requireNonNull(aspectRatio, "aspectRatio");
        Objects.requireNonNull(preset, "preset");

        int rotation = ((rotationDegrees % 360) + 360) % 360;
        boolean swapsAxes = rotation == 90 || rotation == 270;
        int rotatedWidth = swapsAxes ? rawHeight : rawWidth;
        int rotatedHeight = swapsAxes ? rawWidth : rawHeight;

        boolean landscape = rotatedWidth > rotatedHeight;
        CropMath.CropRect crop = aspectRatio.centerCrop(rotatedWidth, rotatedHeight, landscape);
        int cropWidth = crop.getWidth();
        int cropHeight = crop.getHeight();

        int longEdge = preset.getPortraitHeight();
        int outputWidth;
        int outputHeight;
        if (cropWidth >= cropHeight) {
            outputWidth = longEdge;
            outputHeight = roundToEven((double) longEdge * cropHeight / cropWidth);
        } else {
            outputHeight = longEdge;
            outputWidth = roundToEven((double) longEdge * cropWidth / cropHeight);
        }

        float scale = Math.max((float) outputWidth / cropWidth,
                (float) outputHeight / cropHeight);

        // Smallest raw-orientation decode dimensions that can fill the final cropped output
        // without upscaling. Used to keep subsampled JPEG decoding sharp.
        double neededRotatedWidth = outputWidth * ((double) rotatedWidth / cropWidth);
        double neededRotatedHeight = outputHeight * ((double) rotatedHeight / cropHeight);
        int requiredRotatedWidth = (int) Math.ceil(neededRotatedWidth - 1e-4);
        int requiredRotatedHeight = (int) Math.ceil(neededRotatedHeight - 1e-4);
        int requiredSourceWidth = swapsAxes ? requiredRotatedHeight : requiredRotatedWidth;
        int requiredSourceHeight = swapsAxes ? requiredRotatedWidth : requiredRotatedHeight;

        return new Transform(rawWidth, rawHeight, rotation, rotatedWidth, rotatedHeight,
                cropWidth, cropHeight, outputWidth, outputHeight, scale, mirrorHorizontally,
                requiredSourceWidth, requiredSourceHeight);
    }

    private static int roundToEven(double value) {
        int half = (int) Math.round(value * 0.5d);
        return Math.max(2, half * 2);
    }

    public static final class Transform {
        private final int rawWidth;
        private final int rawHeight;
        private final int rotationDegrees;
        private final int rotatedWidth;
        private final int rotatedHeight;
        private final int cropWidth;
        private final int cropHeight;
        private final int outputWidth;
        private final int outputHeight;
        private final float scale;
        private final boolean mirrorHorizontally;
        private final int requiredSourceWidth;
        private final int requiredSourceHeight;

        Transform(int rawWidth, int rawHeight, int rotationDegrees, int rotatedWidth,
                  int rotatedHeight, int cropWidth, int cropHeight, int outputWidth,
                  int outputHeight, float scale, boolean mirrorHorizontally,
                  int requiredSourceWidth, int requiredSourceHeight) {
            this.rawWidth = rawWidth;
            this.rawHeight = rawHeight;
            this.rotationDegrees = rotationDegrees;
            this.rotatedWidth = rotatedWidth;
            this.rotatedHeight = rotatedHeight;
            this.cropWidth = cropWidth;
            this.cropHeight = cropHeight;
            this.outputWidth = outputWidth;
            this.outputHeight = outputHeight;
            this.scale = scale;
            this.mirrorHorizontally = mirrorHorizontally;
            this.requiredSourceWidth = requiredSourceWidth;
            this.requiredSourceHeight = requiredSourceHeight;
        }

        public int getRawWidth() {
            return rawWidth;
        }

        public int getRawHeight() {
            return rawHeight;
        }

        public int getRotationDegrees() {
            return rotationDegrees;
        }

        public int getRotatedWidth() {
            return rotatedWidth;
        }

        public int getRotatedHeight() {
            return rotatedHeight;
        }

        public int getCropWidth() {
            return cropWidth;
        }

        public int getCropHeight() {
            return cropHeight;
        }

        public int getOutputWidth() {
            return outputWidth;
        }

        public int getOutputHeight() {
            return outputHeight;
        }

        public float getScale() {
            return scale;
        }

        public boolean isMirrorHorizontally() {
            return mirrorHorizontally;
        }

        public int getRequiredSourceWidth() {
            return requiredSourceWidth;
        }

        public int getRequiredSourceHeight() {
            return requiredSourceHeight;
        }

        /**
         * Maps one raw-frame point through the exact Canvas Matrix sequence:
         * translate(-raw/2), rotate(rotation), scale(scale), translate(out/2), optional mirror.
         */
        public float[] mapPoint(float x, float y) {
            float centeredX = x - rawWidth * 0.5f;
            float centeredY = y - rawHeight * 0.5f;
            double radians = Math.toRadians(rotationDegrees);
            double cos = Math.cos(radians);
            double sin = Math.sin(radians);
            float rotatedX = (float) (centeredX * cos - centeredY * sin);
            float rotatedY = (float) (centeredX * sin + centeredY * cos);
            float mappedX = rotatedX * scale + outputWidth * 0.5f;
            float mappedY = rotatedY * scale + outputHeight * 0.5f;
            if (mirrorHorizontally) {
                mappedX = outputWidth - mappedX;
            }
            return new float[]{mappedX, mappedY};
        }
    }
}
