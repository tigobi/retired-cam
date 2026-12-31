package com.example.retiredcam.logic;

import java.util.Objects;

/**
 * Session storage for the first processed half of a ½ diptych. Keeps only the encoded JPEG bytes
 * and the metadata needed to match the second half, so half-frames survive idle camera sleep.
 */
public final class HalfFrameSession {
    private Half firstHalf;

    public boolean hasFirstHalf() {
        return firstHalf != null;
    }

    public void armFirstHalf(byte[] jpegBytes, int width, int height,
                             boolean landscape, FilmStyle style) {
        Objects.requireNonNull(jpegBytes, "jpegBytes");
        Objects.requireNonNull(style, "style");
        if (jpegBytes.length == 0) {
            throw new IllegalArgumentException("jpegBytes must not be empty");
        }
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException(
                    "Dimensions must be positive: " + width + "x" + height);
        }
        firstHalf = new Half(jpegBytes, width, height, landscape, style);
    }

    public Half consumeFirstHalf() {
        Half consumed = firstHalf;
        firstHalf = null;
        return consumed;
    }

    public void clear() {
        firstHalf = null;
    }

    public static final class Half {
        private final byte[] jpegBytes;
        private final int width;
        private final int height;
        private final boolean landscape;
        private final FilmStyle style;

        Half(byte[] jpegBytes, int width, int height, boolean landscape, FilmStyle style) {
            this.jpegBytes = jpegBytes;
            this.width = width;
            this.height = height;
            this.landscape = landscape;
            this.style = style;
        }

        public byte[] getJpegBytes() {
            return jpegBytes;
        }

        public int getWidth() {
            return width;
        }

        public int getHeight() {
            return height;
        }

        public boolean isLandscape() {
            return landscape;
        }

        public FilmStyle getStyle() {
            return style;
        }
    }
}
