package com.example.retiredcam.logic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Pure-Java editorial collage geometry: 1600px canvas, two columns, 4 frames in 2 rows or
 * 5-6 frames in 3 rows, square center-inside photo slots, captions under each slot and a clean
 * footer divider/row. No Android types are referenced here.
 */
public final class CollageLayout {
    public static final int MIN_FRAMES = 4;
    public static final int MAX_FRAMES = 6;
    public static final int COLUMNS = 2;
    public static final int SHEET_WIDTH = 1600;

    /** 5.5% of canvas width on all outer edges. */
    public static final int OUTER_MARGIN = Math.round(SHEET_WIDTH * 0.055f);
    /** 3.5% column gap. */
    public static final int COLUMN_GAP = Math.round(SHEET_WIDTH * 0.035f);
    /** 4.5% row gap. */
    public static final int ROW_GAP = Math.round(SHEET_WIDTH * 0.045f);

    public static final int SLOT_SIZE =
            (SHEET_WIDTH - 2 * OUTER_MARGIN - (COLUMNS - 1) * COLUMN_GAP) / COLUMNS;
    public static final int CAPTION_AREA = 60;
    public static final int CAPTION_BASELINE_OFFSET = 38;
    public static final int ROW_PITCH = SLOT_SIZE + CAPTION_AREA + ROW_GAP;

    public static final int FOOTER_GAP = 56;
    public static final int FOOTER_DIVIDER_HEIGHT = 1;
    public static final int FOOTER_BASELINE_OFFSET = 48;

    private final int frameCount;
    private final int rowCount;
    private final int sheetHeight;
    private final int footerDividerY;
    private final int footerBaselineY;
    private final List<FrameSlot> frameSlots;

    public CollageLayout(int frameCount) {
        if (frameCount < MIN_FRAMES || frameCount > MAX_FRAMES) {
            throw new IllegalArgumentException(
                    "Collage needs " + MIN_FRAMES + "-" + MAX_FRAMES + " frames: " + frameCount);
        }
        this.frameCount = frameCount;
        this.rowCount = (frameCount + COLUMNS - 1) / COLUMNS;

        List<FrameSlot> slots = new ArrayList<>(frameCount);
        for (int index = 0; index < frameCount; index++) {
            int row = index / COLUMNS;
            int column = index % COLUMNS;
            int left = OUTER_MARGIN + column * (SLOT_SIZE + COLUMN_GAP);
            int top = OUTER_MARGIN + row * ROW_PITCH;
            Rect slotRect = new Rect(left, top, SLOT_SIZE, SLOT_SIZE);
            slots.add(new FrameSlot(
                    index,
                    frameLabel(index),
                    slotRect,
                    slotRect.getBottom() + CAPTION_BASELINE_OFFSET));
        }
        this.frameSlots = Collections.unmodifiableList(slots);

        int lastSlotBottom = OUTER_MARGIN + (rowCount - 1) * ROW_PITCH + SLOT_SIZE;
        this.footerDividerY = lastSlotBottom + CAPTION_AREA + FOOTER_GAP;
        this.footerBaselineY = footerDividerY + FOOTER_BASELINE_OFFSET;
        this.sheetHeight = footerBaselineY + OUTER_MARGIN;
    }

    public static String frameLabel(int zeroBasedIndex) {
        if (zeroBasedIndex < 0 || zeroBasedIndex >= MAX_FRAMES) {
            throw new IllegalArgumentException("Frame index out of range: " + zeroBasedIndex);
        }
        return String.format(Locale.US, "%02d", zeroBasedIndex + 1);
    }

    /**
     * Aspect-preserving centerInside placement of an image inside a slot rect.
     */
    public static Rect centerInside(Rect slot, int imageWidth, int imageHeight) {
        Objects.requireNonNull(slot, "slot");
        if (imageWidth <= 0 || imageHeight <= 0) {
            throw new IllegalArgumentException(
                    "Image dimensions must be positive: " + imageWidth + "x" + imageHeight);
        }
        float scale = Math.min(
                slot.getWidth() / (float) imageWidth,
                slot.getHeight() / (float) imageHeight);
        int width = Math.max(1, Math.min(slot.getWidth(), Math.round(imageWidth * scale)));
        int height = Math.max(1, Math.min(slot.getHeight(), Math.round(imageHeight * scale)));
        int left = slot.getLeft() + (slot.getWidth() - width) / 2;
        int top = slot.getTop() + (slot.getHeight() - height) / 2;
        return new Rect(left, top, width, height);
    }

    public int getFrameCount() {
        return frameCount;
    }

    public int getRowCount() {
        return rowCount;
    }

    public int getSheetWidth() {
        return SHEET_WIDTH;
    }

    public int getSheetHeight() {
        return sheetHeight;
    }

    public int getFooterDividerY() {
        return footerDividerY;
    }

    public int getFooterBaselineY() {
        return footerBaselineY;
    }

    public int getFooterLeft() {
        return OUTER_MARGIN;
    }

    public int getFooterRight() {
        return SHEET_WIDTH - OUTER_MARGIN;
    }

    public List<FrameSlot> getFrameSlots() {
        return frameSlots;
    }

    public static final class Rect {
        private final int left;
        private final int top;
        private final int width;
        private final int height;

        public Rect(int left, int top, int width, int height) {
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
            if (!(other instanceof Rect)) {
                return false;
            }
            Rect that = (Rect) other;
            return left == that.left && top == that.top
                    && width == that.width && height == that.height;
        }

        @Override
        public int hashCode() {
            return Objects.hash(left, top, width, height);
        }

        @Override
        public String toString() {
            return "Rect(" + left + "," + top + " " + width + "x" + height + ")";
        }
    }

    public static final class FrameSlot {
        private final int index;
        private final String frameLabel;
        private final Rect slotRect;
        private final int captionBaselineY;

        FrameSlot(int index, String frameLabel, Rect slotRect, int captionBaselineY) {
            this.index = index;
            this.frameLabel = frameLabel;
            this.slotRect = slotRect;
            this.captionBaselineY = captionBaselineY;
        }

        public int getIndex() {
            return index;
        }

        public String getFrameLabel() {
            return frameLabel;
        }

        public Rect getSlotRect() {
            return slotRect;
        }

        public Rect getImageRect() {
            return slotRect;
        }

        public int getCaptionX() {
            return slotRect.getLeft();
        }

        public int getCaptionBaselineY() {
            return captionBaselineY;
        }
    }
}
