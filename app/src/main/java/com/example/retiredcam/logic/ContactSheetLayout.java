package com.example.retiredcam.logic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Pure-Java geometry for a high-resolution 35mm-style contact sheet.
 * Two columns, up to three rows (4-6 frames), 600x800 image windows, procedural sprocket holes,
 * header and frame/style label baselines. No Android types are referenced here.
 */
public final class ContactSheetLayout {
    public static final int MIN_FRAMES = 4;
    public static final int MAX_FRAMES = 6;
    public static final int COLUMNS = 2;
    public static final int SHEET_WIDTH = 1600;

    public static final int IMAGE_WIDTH = 600;
    public static final int IMAGE_HEIGHT = 800;
    public static final int COLUMN_GAP = 96;
    public static final int OUTER_MARGIN_X =
            (SHEET_WIDTH - COLUMNS * IMAGE_WIDTH - (COLUMNS - 1) * COLUMN_GAP) / 2;

    public static final int HEADER_MARGIN_X = 72;
    public static final int HEADER_BASELINE_Y = 168;
    public static final int HEADER_RULE_Y = 198;
    public static final int CONTENT_TOP = 236;

    public static final int ROW_PITCH = 932;
    public static final int NUMBER_BASELINE_OFFSET = 42;
    public static final int STYLE_BASELINE_OFFSET = 78;
    public static final int BOTTOM_BAND_SPACE = 158;

    public static final int SPROCKET_HOLE_COUNT = 12;
    public static final int SPROCKET_HOLE_WIDTH = 68;
    public static final int SPROCKET_HOLE_HEIGHT = 44;
    public static final int SPROCKET_EDGE_MARGIN_X = 56;
    public static final int SPROCKET_TOP_Y = 30;
    public static final int SPROCKET_BOTTOM_MARGIN = 30;

    private final int frameCount;
    private final int rowCount;
    private final int sheetHeight;
    private final List<Rect> sprocketHoles;
    private final List<FrameSlot> frameSlots;

    public ContactSheetLayout(int frameCount) {
        if (frameCount < MIN_FRAMES || frameCount > MAX_FRAMES) {
            throw new IllegalArgumentException(
                    "Contact sheet needs " + MIN_FRAMES + "-" + MAX_FRAMES + " frames: " + frameCount);
        }
        this.frameCount = frameCount;
        this.rowCount = (frameCount + COLUMNS - 1) / COLUMNS;
        this.sheetHeight = CONTENT_TOP + (rowCount - 1) * ROW_PITCH
                + IMAGE_HEIGHT + STYLE_BASELINE_OFFSET + BOTTOM_BAND_SPACE;

        List<FrameSlot> slots = new ArrayList<>(frameCount);
        for (int index = 0; index < frameCount; index++) {
            int row = index / COLUMNS;
            int column = index % COLUMNS;
            int left = OUTER_MARGIN_X + column * (IMAGE_WIDTH + COLUMN_GAP);
            int top = CONTENT_TOP + row * ROW_PITCH;
            Rect imageRect = new Rect(left, top, IMAGE_WIDTH, IMAGE_HEIGHT);
            int imageBottom = imageRect.getBottom();
            slots.add(new FrameSlot(
                    index,
                    frameLabel(index),
                    imageRect,
                    left,
                    imageBottom + NUMBER_BASELINE_OFFSET,
                    imageBottom + STYLE_BASELINE_OFFSET));
        }
        this.frameSlots = Collections.unmodifiableList(slots);

        List<Rect> holes = new ArrayList<>(SPROCKET_HOLE_COUNT * 2);
        int span = SHEET_WIDTH - 2 * SPROCKET_EDGE_MARGIN_X - SPROCKET_HOLE_WIDTH;
        int bottomY = sheetHeight - SPROCKET_BOTTOM_MARGIN - SPROCKET_HOLE_HEIGHT;
        for (int i = 0; i < SPROCKET_HOLE_COUNT; i++) {
            int x = SPROCKET_EDGE_MARGIN_X + Math.round(i * span / (float) (SPROCKET_HOLE_COUNT - 1));
            holes.add(new Rect(x, SPROCKET_TOP_Y, SPROCKET_HOLE_WIDTH, SPROCKET_HOLE_HEIGHT));
        }
        for (int i = 0; i < SPROCKET_HOLE_COUNT; i++) {
            int x = SPROCKET_EDGE_MARGIN_X + Math.round(i * span / (float) (SPROCKET_HOLE_COUNT - 1));
            holes.add(new Rect(x, bottomY, SPROCKET_HOLE_WIDTH, SPROCKET_HOLE_HEIGHT));
        }
        this.sprocketHoles = Collections.unmodifiableList(holes);
    }

    public static String frameLabel(int zeroBasedIndex) {
        if (zeroBasedIndex < 0 || zeroBasedIndex >= MAX_FRAMES) {
            throw new IllegalArgumentException("Frame index out of range: " + zeroBasedIndex);
        }
        return String.format(Locale.US, "%02dA", zeroBasedIndex + 1);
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

    public int getHeaderLeft() {
        return HEADER_MARGIN_X;
    }

    public int getHeaderRight() {
        return SHEET_WIDTH - HEADER_MARGIN_X;
    }

    public int getHeaderBaselineY() {
        return HEADER_BASELINE_Y;
    }

    public int getHeaderRuleY() {
        return HEADER_RULE_Y;
    }

    public List<Rect> getSprocketHoles() {
        return sprocketHoles;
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

        public boolean contains(int x, int y) {
            return x >= left && x < getRight() && y >= top && y < getBottom();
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
        private final Rect imageRect;
        private final int numberX;
        private final int numberBaselineY;
        private final int styleX;
        private final int styleBaselineY;

        FrameSlot(int index, String frameLabel, Rect imageRect,
                  int numberX, int numberBaselineY, int styleBaselineY) {
            this.index = index;
            this.frameLabel = frameLabel;
            this.imageRect = imageRect;
            this.numberX = numberX;
            this.numberBaselineY = numberBaselineY;
            this.styleX = numberX;
            this.styleBaselineY = styleBaselineY;
        }

        public int getIndex() {
            return index;
        }

        public String getFrameLabel() {
            return frameLabel;
        }

        public Rect getImageRect() {
            return imageRect;
        }

        public int getNumberX() {
            return numberX;
        }

        public int getNumberBaselineY() {
            return numberBaselineY;
        }

        public int getStyleX() {
            return styleX;
        }

        public int getStyleBaselineY() {
            return styleBaselineY;
        }
    }
}
