package com.example.retiredcam.logic;

/**
 * Pure-Java center-crop and 480p target calculations.
 * Portrait frames target 3:4 (480x640); landscape/square frames target 4:3 (640x480).
 */
public final class CropMath {
    public static final int LANDSCAPE_WIDTH = 640;
    public static final int LANDSCAPE_HEIGHT = 480;
    public static final int PORTRAIT_WIDTH = 480;
    public static final int PORTRAIT_HEIGHT = 640;

    private CropMath() {
    }

    public static boolean isPortrait(int sourceWidth, int sourceHeight) {
        requirePositive(sourceWidth, sourceHeight);
        return sourceHeight > sourceWidth;
    }

    public static Dimensions targetDimensions(int sourceWidth, int sourceHeight) {
        return targetDimensions(sourceWidth, sourceHeight, ResolutionPreset.P480);
    }

    /**
     * Chooses the portrait or landscape target dimensions for the selected output preset while
     * preserving the orientation of the rotated source frame.
     */
    public static Dimensions targetDimensions(int sourceWidth, int sourceHeight, ResolutionPreset preset) {
        if (preset == null) {
            throw new IllegalArgumentException("preset must not be null");
        }
        if (isPortrait(sourceWidth, sourceHeight)) {
            return new Dimensions(preset.getPortraitWidth(), preset.getPortraitHeight());
        }
        return new Dimensions(preset.getLandscapeWidth(), preset.getLandscapeHeight());
    }

    /**
     * Largest integer-pixel crop with the target aspect ratio, centered in the source image.
     */
    public static CropRect centerCrop(int sourceWidth, int sourceHeight) {
        requirePositive(sourceWidth, sourceHeight);
        long sw = sourceWidth;
        long sh = sourceHeight;
        int cropWidth;
        int cropHeight;

        if (isPortrait(sourceWidth, sourceHeight)) {
            // Target 3:4. If the source is at least as tall as 3:4, trim top/bottom; else trim sides.
            if (sw * 4L <= sh * 3L) {
                cropWidth = sourceWidth;
                cropHeight = Math.max(1, (int) (sw * 4L / 3L));
            } else {
                cropHeight = sourceHeight;
                cropWidth = Math.max(1, (int) (sh * 3L / 4L));
            }
        } else {
            // Target 4:3. If the source is at least as wide as 4:3, trim sides; else trim top/bottom.
            if (sw * 3L >= sh * 4L) {
                cropHeight = sourceHeight;
                cropWidth = Math.max(1, (int) (sh * 4L / 3L));
            } else {
                cropWidth = sourceWidth;
                cropHeight = Math.max(1, (int) (sw * 3L / 4L));
            }
        }

        int left = (sourceWidth - cropWidth) / 2;
        int top = (sourceHeight - cropHeight) / 2;
        return new CropRect(left, top, cropWidth, cropHeight);
    }

    private static void requirePositive(int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Dimensions must be positive: " + width + "x" + height);
        }
    }

    public static final class Dimensions {
        private final int width;
        private final int height;

        public Dimensions(int width, int height) {
            this.width = width;
            this.height = height;
        }

        public int getWidth() {
            return width;
        }

        public int getHeight() {
            return height;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Dimensions)) {
                return false;
            }
            Dimensions that = (Dimensions) other;
            return width == that.width && height == that.height;
        }

        @Override
        public int hashCode() {
            return 31 * width + height;
        }

        @Override
        public String toString() {
            return width + "x" + height;
        }
    }

    public static final class CropRect {
        private final int left;
        private final int top;
        private final int width;
        private final int height;

        public CropRect(int left, int top, int width, int height) {
            this.left = left;
            this.top = top;
            this.width = width;
            this.height = height;
        }

        public int getLeft() {
            return left;
        }

        public int getTop() {
            return top;
        }

        public int getWidth() {
            return width;
        }

        public int getHeight() {
            return height;
        }

        public int getRight() {
            return left + width;
        }

        public int getBottom() {
            return top + height;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof CropRect)) {
                return false;
            }
            CropRect that = (CropRect) other;
            return left == that.left && top == that.top
                    && width == that.width && height == that.height;
        }

        @Override
        public int hashCode() {
            int result = left;
            result = 31 * result + top;
            result = 31 * result + width;
            result = 31 * result + height;
            return result;
        }

        @Override
        public String toString() {
            return "CropRect(" + left + "," + top + " " + width + "x" + height + ")";
        }
    }
}
