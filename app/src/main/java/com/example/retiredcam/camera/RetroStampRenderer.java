package com.example.retiredcam.camera;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import com.example.retiredcam.logic.FilmStyle;

import java.util.Calendar;
import java.util.Locale;

/**
 * Procedural retro date back stamps drawn directly onto the final, already-rotated and cropped
 * bitmap. No external fonts or rendered assets are used: CONTAX T2 renders a genuine 7-segment
 * amber LED data back and CCD 2005 renders a 5x7 dot-matrix digicam date + time stamp.
 */
public final class RetroStampRenderer {
    private static final float MARGIN_HORIZONTAL_RATIO = 0.055f;
    private static final float MARGIN_BOTTOM_RATIO = 0.045f;

    private static final float QUARTZ_GLYPH_HEIGHT_RATIO = 0.036f;
    private static final float DIGITAL_GLYPH_HEIGHT_RATIO = 0.033f;

    private static final int QUARTZ_BLEED_COLOR = 0x48FF2A00;
    private static final int QUARTZ_HALO_COLOR = 0x8CFF5500;
    private static final int QUARTZ_CORE_COLOR = 0xFFFFA040;
    private static final float QUARTZ_BLEED_SCALE = 2.6f;
    private static final float QUARTZ_HALO_SCALE = 1.6f;
    private static final float QUARTZ_SKEW_X = -0.11f;

    private static final int DIGITAL_EDGE_COLOR = 0x991A0C00;
    private static final int DIGITAL_GLOW_COLOR = 0x55FF9000;
    private static final int DIGITAL_CORE_COLOR = 0xFFFFB820;
    private static final float DIGITAL_DOT_SIZE = 0.84f;
    private static final float DIGITAL_DOT_RADIUS = 0.15f;
    private static final float DIGITAL_EDGE_OFFSET = 0.35f;
    private static final float DIGITAL_GLOW_EXPANSION = 0.30f;

    /** Segment bits: A top, B upper-right, C lower-right, D bottom, E lower-left, F upper-left, G middle. */
    private static final int SEG_A = 1;
    private static final int SEG_B = 1 << 1;
    private static final int SEG_C = 1 << 2;
    private static final int SEG_D = 1 << 3;
    private static final int SEG_E = 1 << 4;
    private static final int SEG_F = 1 << 5;
    private static final int SEG_G = 1 << 6;

    private static final int[] SEGMENT_MASKS = {
            SEG_A | SEG_B | SEG_C | SEG_D | SEG_E | SEG_F,
            SEG_B | SEG_C,
            SEG_A | SEG_B | SEG_G | SEG_E | SEG_D,
            SEG_A | SEG_B | SEG_G | SEG_C | SEG_D,
            SEG_F | SEG_G | SEG_B | SEG_C,
            SEG_A | SEG_F | SEG_G | SEG_C | SEG_D,
            SEG_A | SEG_F | SEG_G | SEG_E | SEG_C | SEG_D,
            SEG_A | SEG_B | SEG_C,
            SEG_A | SEG_B | SEG_C | SEG_D | SEG_E | SEG_F | SEG_G,
            SEG_A | SEG_B | SEG_C | SEG_D | SEG_F | SEG_G
    };

    /** Compact built-in 5x7 bitmap font for digits 0-9 (one 5-bit row mask per bitmap row). */
    private static final int[][] DIGIT_FONT_5X7 = {
            {0b01110, 0b10001, 0b10001, 0b10001, 0b10001, 0b10001, 0b01110},
            {0b00100, 0b01100, 0b00100, 0b00100, 0b00100, 0b00100, 0b01110},
            {0b01110, 0b10001, 0b00001, 0b00010, 0b00100, 0b01000, 0b11111},
            {0b11110, 0b00001, 0b00001, 0b01110, 0b00001, 0b00001, 0b11110},
            {0b00010, 0b00110, 0b01010, 0b10010, 0b11111, 0b00010, 0b00010},
            {0b11111, 0b10000, 0b10000, 0b11110, 0b00001, 0b00001, 0b11110},
            {0b01110, 0b10000, 0b10000, 0b11110, 0b10001, 0b10001, 0b01110},
            {0b11111, 0b00001, 0b00010, 0b00100, 0b01000, 0b01000, 0b01000},
            {0b01110, 0b10001, 0b10001, 0b01110, 0b10001, 0b10001, 0b01110},
            {0b01110, 0b10001, 0b10001, 0b01111, 0b00001, 0b00001, 0b01110}
    };

    /** 3-column slash glyph rows. */
    private static final int[] SLASH_FONT = {
            0b001, 0b001, 0b010, 0b010, 0b010, 0b100, 0b100
    };

    /** 3-column colon glyph rows (two crisp stacked dots). */
    private static final int[] COLON_FONT = {
            0b000, 0b010, 0b010, 0b000, 0b010, 0b010, 0b000
    };

    private RetroStampRenderer() {
    }

    /**
     * Formats the CONTAX T2 quartz date back: apostrophe + two-digit year, month and day.
     */
    public static String formatQuartzDate(long timestampMillis) {
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(timestampMillis);
        int year = calendar.get(Calendar.YEAR) % 100;
        int month = calendar.get(Calendar.MONTH) + 1;
        int day = calendar.get(Calendar.DAY_OF_MONTH);
        return String.format(Locale.US, "'%02d %02d %02d", year, month, day);
    }

    /**
     * Formats the CCD 2005 digicam date + 24-hour time stamp.
     */
    public static String formatDigicamStamp(long timestampMillis) {
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(timestampMillis);
        int year = calendar.get(Calendar.YEAR);
        int month = calendar.get(Calendar.MONTH) + 1;
        int day = calendar.get(Calendar.DAY_OF_MONTH);
        int hour = calendar.get(Calendar.HOUR_OF_DAY);
        int minute = calendar.get(Calendar.MINUTE);
        return String.format(Locale.US, "%04d/%02d/%02d %02d:%02d",
                year, month, day, hour, minute);
    }

    public static void draw(Bitmap output, FilmStyle style, long timestampMillis) {
        if (output == null || output.isRecycled() || style == null) {
            return;
        }
        FilmStyle.DateStampStyle stampStyle = style.getDateStampStyle();
        if (stampStyle == FilmStyle.DateStampStyle.NONE) {
            return;
        }
        int width = output.getWidth();
        int height = output.getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        Canvas canvas = new Canvas(output);
        if (stampStyle == FilmStyle.DateStampStyle.QUARTZ) {
            String text = formatQuartzDate(timestampMillis);
            StampMetrics metrics = measureQuartz(width, height, text);
            if (metrics.getGlyphHeight() > 0f) {
                drawQuartz(canvas, text, metrics);
            }
        } else if (stampStyle == FilmStyle.DateStampStyle.DIGITAL) {
            String text = formatDigicamStamp(timestampMillis);
            StampMetrics metrics = measureDigicam(width, height, text);
            if (metrics.getGlyphHeight() > 0f) {
                drawDigicam(canvas, text, metrics);
            }
        }
    }

    /**
     * Measures the final stamp box after fitting the nominal glyph height to the frame width.
     * Kept pure-Java so unit tests can verify the box never overflows the horizontal margins.
     */
    public static StampMetrics measureStamp(FilmStyle.DateStampStyle stampStyle,
                                            int width, int height, long timestampMillis) {
        if (stampStyle == null || stampStyle == FilmStyle.DateStampStyle.NONE
                || width <= 0 || height <= 0) {
            return new StampMetrics(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f);
        }
        if (stampStyle == FilmStyle.DateStampStyle.QUARTZ) {
            return measureQuartz(width, height, formatQuartzDate(timestampMillis));
        }
        return measureDigicam(width, height, formatDigicamStamp(timestampMillis));
    }

    static StampMetrics measureQuartz(int width, int height, String text) {
        float shortSide = Math.min(width, height);
        float marginHorizontal = shortSide * MARGIN_HORIZONTAL_RATIO;
        float marginBottom = shortSide * MARGIN_BOTTOM_RATIO;
        float nominalGlyphHeight = shortSide * QUARTZ_GLYPH_HEIGHT_RATIO;
        float totalWidth = measureQuartzWidth(text, nominalGlyphHeight);
        float glyphHeight = fitGlyphHeight(nominalGlyphHeight, totalWidth,
                width, marginHorizontal);
        totalWidth = measureQuartzWidth(text, glyphHeight);
        return buildMetrics(glyphHeight, totalWidth, width, height,
                marginHorizontal, marginBottom);
    }

    static StampMetrics measureDigicam(int width, int height, String text) {
        float shortSide = Math.min(width, height);
        float marginHorizontal = shortSide * MARGIN_HORIZONTAL_RATIO;
        float marginBottom = shortSide * MARGIN_BOTTOM_RATIO;
        float nominalGlyphHeight = shortSide * DIGITAL_GLYPH_HEIGHT_RATIO;
        float totalWidth = measureDigicamWidth(text, nominalGlyphHeight);
        float glyphHeight = fitGlyphHeight(nominalGlyphHeight, totalWidth,
                width, marginHorizontal);
        totalWidth = measureDigicamWidth(text, glyphHeight);
        return buildMetrics(glyphHeight, totalWidth, width, height,
                marginHorizontal, marginBottom);
    }

    private static float fitGlyphHeight(float nominalGlyphHeight, float nominalWidth,
                                        int bitmapWidth, float marginHorizontal) {
        float maxAllowedW = bitmapWidth - 2f * marginHorizontal;
        if (nominalWidth > maxAllowedW && nominalWidth > 0f && maxAllowedW > 0f) {
            return nominalGlyphHeight * (maxAllowedW / nominalWidth);
        }
        return nominalGlyphHeight;
    }

    private static StampMetrics buildMetrics(float glyphHeight, float totalWidth,
                                             int width, int height,
                                             float marginHorizontal, float marginBottom) {
        float left = width - marginHorizontal - totalWidth;
        float top = height - marginBottom - glyphHeight;
        return new StampMetrics(glyphHeight, totalWidth, marginHorizontal, marginBottom,
                left, top, left + totalWidth, top + glyphHeight);
    }

    static float measureQuartzWidth(String text, float glyphHeight) {
        float digitWidth = glyphHeight * 0.58f;
        float charGap = glyphHeight * 0.22f;
        float totalWidth = 0f;
        for (int i = 0; i < text.length(); i++) {
            totalWidth += quartzAdvance(text.charAt(i), glyphHeight, digitWidth);
            if (i < text.length() - 1) {
                totalWidth += charGap;
            }
        }
        return totalWidth;
    }

    static float measureDigicamWidth(String text, float glyphHeight) {
        float dotPitch = glyphHeight / 7f;
        float charGap = dotPitch;
        float totalWidth = 0f;
        for (int i = 0; i < text.length(); i++) {
            totalWidth += digicamColumns(text.charAt(i)) * dotPitch;
            if (i < text.length() - 1) {
                totalWidth += charGap;
            }
        }
        return totalWidth;
    }

    private static void drawQuartz(Canvas canvas, String text, StampMetrics metrics) {
        float glyphHeight = metrics.getGlyphHeight();
        float digitWidth = glyphHeight * 0.58f;
        float charGap = glyphHeight * 0.22f;
        float baseWidth = glyphHeight * 0.095f;

        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStrokeJoin(Paint.Join.ROUND);
        Path apostrophe = new Path();

        canvas.save();
        canvas.translate(metrics.getLeft(), metrics.getTop());
        canvas.skew(QUARTZ_SKEW_X, 0f);

        drawQuartzLayer(canvas, paint, apostrophe, text, glyphHeight, digitWidth, charGap,
                baseWidth * QUARTZ_BLEED_SCALE, QUARTZ_BLEED_COLOR);
        drawQuartzLayer(canvas, paint, apostrophe, text, glyphHeight, digitWidth, charGap,
                baseWidth * QUARTZ_HALO_SCALE, QUARTZ_HALO_COLOR);
        drawQuartzLayer(canvas, paint, apostrophe, text, glyphHeight, digitWidth, charGap,
                baseWidth, QUARTZ_CORE_COLOR);

        canvas.restore();
    }

    private static float quartzAdvance(char character, float glyphHeight, float digitWidth) {
        if (character == '\'') {
            return glyphHeight * 0.20f;
        }
        if (character == ' ') {
            return glyphHeight * 0.34f;
        }
        return digitWidth;
    }

    private static void drawQuartzLayer(Canvas canvas, Paint paint, Path apostrophe, String text,
                                        float glyphHeight, float digitWidth, float charGap,
                                        float strokeWidth, int color) {
        paint.setColor(color);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(strokeWidth);
        paint.setStyle(Paint.Style.STROKE);

        float cursor = 0f;
        for (int i = 0; i < text.length(); i++) {
            char character = text.charAt(i);
            if (character == '\'') {
                drawQuartzApostrophe(canvas, paint, apostrophe, cursor, glyphHeight, strokeWidth);
            } else if (character >= '0' && character <= '9') {
                drawQuartzDigit(canvas, paint, cursor, digitWidth, glyphHeight,
                        strokeWidth, SEGMENT_MASKS[character - '0']);
            }
            // Spaces advance the cursor without drawing.
            cursor += quartzAdvance(character, glyphHeight, digitWidth);
            if (i < text.length() - 1) {
                cursor += charGap;
            }
        }
    }

    private static void drawQuartzApostrophe(Canvas canvas, Paint paint, Path path, float x,
                                             float glyphHeight, float width) {
        // Sharp tapered wedge tucked near the top of the digit cell.
        float topY = 0f;
        float bottomY = glyphHeight * 0.30f;
        float topCenter = x + glyphHeight * 0.125f;
        float bottomCenter = x + glyphHeight * 0.075f;
        float topHalf = width * 0.46f;
        float bottomHalf = width * 0.20f;
        path.reset();
        path.moveTo(topCenter - topHalf, topY);
        path.lineTo(topCenter + topHalf, topY);
        path.lineTo(bottomCenter + bottomHalf, bottomY);
        path.lineTo(bottomCenter - bottomHalf, bottomY);
        path.close();
        paint.setStyle(Paint.Style.FILL);
        canvas.drawPath(path, paint);
        paint.setStyle(Paint.Style.STROKE);
    }

    private static void drawQuartzDigit(Canvas canvas, Paint paint, float x, float digitWidth,
                                        float glyphHeight, float strokeWidth, int mask) {
        float pad = strokeWidth * 0.55f;
        float gap = strokeWidth * 0.85f;
        float left = x + pad;
        float right = x + digitWidth - pad;
        float top = pad;
        float middle = glyphHeight * 0.5f;
        float bottom = glyphHeight - pad;

        if ((mask & SEG_A) != 0) {
            canvas.drawLine(left + gap, top, right - gap, top, paint);
        }
        if ((mask & SEG_G) != 0) {
            canvas.drawLine(left + gap, middle, right - gap, middle, paint);
        }
        if ((mask & SEG_D) != 0) {
            canvas.drawLine(left + gap, bottom, right - gap, bottom, paint);
        }
        if ((mask & SEG_F) != 0) {
            canvas.drawLine(left, top + gap, left, middle - gap, paint);
        }
        if ((mask & SEG_B) != 0) {
            canvas.drawLine(right, top + gap, right, middle - gap, paint);
        }
        if ((mask & SEG_E) != 0) {
            canvas.drawLine(left, middle + gap, left, bottom - gap, paint);
        }
        if ((mask & SEG_C) != 0) {
            canvas.drawLine(right, middle + gap, right, bottom - gap, paint);
        }
    }

    private static void drawDigicam(Canvas canvas, String text, StampMetrics metrics) {
        float glyphHeight = metrics.getGlyphHeight();
        float dotPitch = glyphHeight / 7f;
        float charGap = dotPitch;
        float left = metrics.getLeft();
        float top = metrics.getTop();

        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.FILL);
        RectF block = new RectF();

        // 1. Subtle dark contrast edge offset down-right so the stamp reads over bright sky.
        drawDigicamLayer(canvas, paint, block, text, left, top, dotPitch, charGap,
                DIGITAL_DOT_SIZE, DIGITAL_DOT_RADIUS, DIGITAL_EDGE_OFFSET, 0f,
                DIGITAL_EDGE_COLOR);
        // 2. Subtle amber glow expanded slightly around every micro-block.
        drawDigicamLayer(canvas, paint, block, text, left, top, dotPitch, charGap,
                DIGITAL_DOT_SIZE, DIGITAL_DOT_RADIUS, 0f, DIGITAL_GLOW_EXPANSION,
                DIGITAL_GLOW_COLOR);
        // 3. Crisp amber-yellow pixel core.
        drawDigicamLayer(canvas, paint, block, text, left, top, dotPitch, charGap,
                DIGITAL_DOT_SIZE, DIGITAL_DOT_RADIUS, 0f, 0f, DIGITAL_CORE_COLOR);
    }

    private static void drawDigicamLayer(Canvas canvas, Paint paint, RectF block, String text,
                                         float left, float top, float dotPitch, float charGap,
                                         float dotSizeRatio, float radiusRatio, float offsetRatio,
                                         float expansionRatio, int color) {
        paint.setColor(color);
        float size = (dotSizeRatio + expansionRatio) * dotPitch;
        float halfExpansion = expansionRatio * dotPitch * 0.5f;
        float radius = (radiusRatio + expansionRatio * 0.5f) * dotPitch;
        float offsetX = offsetRatio * dotPitch;
        float offsetY = offsetRatio * dotPitch;
        float cursor = left + offsetX;
        float originY = top + offsetY;
        for (int i = 0; i < text.length(); i++) {
            char character = text.charAt(i);
            int columns = digicamColumns(character);
            for (int row = 0; row < 7; row++) {
                int rowMask = digicamRowMask(character, row);
                if (rowMask == 0) {
                    continue;
                }
                for (int column = 0; column < columns; column++) {
                    if ((rowMask & (1 << (columns - 1 - column))) == 0) {
                        continue;
                    }
                    float x = cursor + column * dotPitch - halfExpansion;
                    float y = originY + row * dotPitch - halfExpansion;
                    block.set(x, y, x + size, y + size);
                    canvas.drawRoundRect(block, radius, radius, paint);
                }
            }
            cursor += columns * dotPitch;
            if (i < text.length() - 1) {
                cursor += charGap;
            }
        }
    }

    /**
     * Pure-Java measured stamp box in bitmap pixel coordinates.
     */
    public static final class StampMetrics {
        private final float glyphHeight;
        private final float totalWidth;
        private final float marginHorizontal;
        private final float marginBottom;
        private final float left;
        private final float top;
        private final float right;
        private final float bottom;

        StampMetrics(float glyphHeight, float totalWidth, float marginHorizontal,
                     float marginBottom, float left, float top, float right, float bottom) {
            this.glyphHeight = glyphHeight;
            this.totalWidth = totalWidth;
            this.marginHorizontal = marginHorizontal;
            this.marginBottom = marginBottom;
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        public float getGlyphHeight() {
            return glyphHeight;
        }

        public float getTotalWidth() {
            return totalWidth;
        }

        public float getMarginHorizontal() {
            return marginHorizontal;
        }

        public float getMarginBottom() {
            return marginBottom;
        }

        public float getLeft() {
            return left;
        }

        public float getTop() {
            return top;
        }

        public float getRight() {
            return right;
        }

        public float getBottom() {
            return bottom;
        }
    }

    private static int digicamColumns(char character) {
        if (character >= '0' && character <= '9') {
            return 5;
        }
        if (character == '/' || character == ':') {
            return 3;
        }
        return 2;
    }

    private static int digicamRowMask(char character, int row) {
        if (character >= '0' && character <= '9') {
            return DIGIT_FONT_5X7[character - '0'][row];
        }
        if (character == '/') {
            return SLASH_FONT[row];
        }
        if (character == ':') {
            return COLON_FONT[row];
        }
        return 0;
    }
}
