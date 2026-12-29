package com.example.retiredcam.camera;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.Log;

import com.example.retiredcam.logic.CropMath;
import com.example.retiredcam.logic.FilmStyle;
import com.example.retiredcam.logic.ResolutionPreset;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Objects;
import java.util.Random;

/**
 * Normalizes camera frames to the selected 4:3/3:4 resolution (480P, 720P or 1080P) and applies
 * one of six film looks. All pixel effects are local Canvas/Java so no external imaging library is needed.
 * Raw exposures used by double exposure live only in memory for the current session.
 */
public final class FilmProcessor {
    public static final String LEGACY_CACHE_FILE_NAME = "last_raw_frame.jpg";
    public static final int OUTPUT_JPEG_QUALITY = 84;
    private static final String LEGACY_CACHE_TEMP_FILE_NAME = LEGACY_CACHE_FILE_NAME + ".tmp";
    private static final String TAG = "FilmProcessor";
    private static final float DOUBLE_EXPOSURE_BLEND_ALPHA = 0.82f;

    private final Random random;

    public FilmProcessor() {
        this(new Random());
    }

    FilmProcessor(Random random) {
        this.random = Objects.requireNonNull(random, "random");
    }

    /**
     * Removes the pre-v2.6 raw-frame disk cache so old sessions can never bleed into a new one.
     */
    public static void deleteLegacyCache(File cacheDir) {
        if (cacheDir == null) {
            return;
        }
        deleteLegacyFile(new File(cacheDir, LEGACY_CACHE_FILE_NAME));
        deleteLegacyFile(new File(cacheDir, LEGACY_CACHE_TEMP_FILE_NAME));
    }

    private static void deleteLegacyFile(File file) {
        if (file.exists() && !file.delete() && file.exists()) {
            Log.w(TAG, "Unable to delete legacy raw cache file: " + file.getName());
        }
    }

    /**
     * Backwards-compatible 480P entry point.
     */
    public Bitmap process(Bitmap source, int rotationDegrees, boolean mirrorHorizontally, FilmStyle style) {
        return process(source, rotationDegrees, mirrorHorizontally, style, ResolutionPreset.P480);
    }

    /**
     * Runs the single-frame pipeline: orientation, front-camera mirroring, 3:4/4:3 center crop,
     * scaling to the selected preset and the selected effect. The source bitmap remains owned by
     * the caller; the returned bitmap is a new mutable bitmap. DOUBLE_EXPOSURE shots use
     * {@link #processDoubleExposure(Bitmap, Bitmap, boolean)} with two in-memory raw exposures.
     */
    public Bitmap process(Bitmap source, int rotationDegrees, boolean mirrorHorizontally,
                          FilmStyle style, ResolutionPreset preset) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(style, "style");
        Objects.requireNonNull(preset, "preset");
        Bitmap raw = null;
        Bitmap result = null;
        boolean successful = false;
        try {
            raw = normalizeRaw(source, rotationDegrees, mirrorHorizontally, preset);
            if (style == FilmStyle.DOUBLE_EXPOSURE) {
                // Single-source fallback never reads another frame; it still uses two fresh passes
                // of the same in-memory raw data so no previous session can leak into the result.
                result = renderDoubleExposure(raw, raw, false);
            } else {
                result = applyStyle(raw, style);
            }
            successful = true;
            return result;
        } finally {
            if (!successful && result != null && !result.isRecycled()) {
                result.recycle();
            }
            if (raw != null && !raw.isRecycled()) {
                raw.recycle();
            }
        }
    }

    /**
     * Normalizes one captured frame into an in-memory raw exposure at the active output preset.
     * The returned ARGB_8888 bitmap is owned by the caller.
     */
    public Bitmap normalizeRaw(Bitmap source, int rotationDegrees, boolean mirrorHorizontally,
                               ResolutionPreset preset) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(preset, "preset");
        if (source.isRecycled()) {
            throw new IllegalArgumentException("Cannot normalize a recycled bitmap");
        }
        return normalize(source, rotationDegrees, mirrorHorizontally, preset);
    }

    /**
     * Blends two freshly captured, already-normalized exposures with a clean SCREEN/alpha composite
     * and a subtle warm edge light leak. The inputs stay owned by the caller.
     *
     * @param naturalShift when true (BLIND rapid burst) the second exposure gets a slight handheld
     *                     shift, scale and roll; when false (LIVE composed pair) the two exposures
     *                     are registered for a clean double image.
     */
    public Bitmap processDoubleExposure(Bitmap firstRaw, Bitmap secondRaw, boolean naturalShift) {
        Objects.requireNonNull(firstRaw, "firstRaw");
        Objects.requireNonNull(secondRaw, "secondRaw");
        if (firstRaw.isRecycled() || secondRaw.isRecycled()) {
            throw new IllegalArgumentException("Cannot blend recycled exposures");
        }
        if (firstRaw.getWidth() != secondRaw.getWidth()
                || firstRaw.getHeight() != secondRaw.getHeight()) {
            throw new IllegalArgumentException("Exposures must share output dimensions");
        }
        return renderDoubleExposure(firstRaw, secondRaw, naturalShift);
    }

    private Bitmap normalize(Bitmap source, int rotationDegrees, boolean mirrorHorizontally,
                             ResolutionPreset preset) {
        int rotation = ((rotationDegrees % 360) + 360) % 360;
        Bitmap oriented = source;
        boolean ownsOriented = false;

        if (rotation != 0) {
            Matrix rotate = new Matrix();
            rotate.setRotate(rotation);
            Bitmap rotated = Bitmap.createBitmap(source, 0, 0, source.getWidth(), source.getHeight(), rotate, true);
            if (rotated != source) {
                oriented = rotated;
                ownsOriented = true;
            }
        }

        if (mirrorHorizontally) {
            Matrix mirror = new Matrix();
            mirror.setScale(-1f, 1f);
            Bitmap mirrored = Bitmap.createBitmap(oriented, 0, 0, oriented.getWidth(), oriented.getHeight(), mirror, true);
            if (ownsOriented && mirrored != oriented) {
                oriented.recycle();
            }
            oriented = mirrored;
            ownsOriented = true;
        }

        try {
            CropMath.CropRect crop = CropMath.centerCrop(oriented.getWidth(), oriented.getHeight());
            CropMath.Dimensions target = CropMath.targetDimensions(
                    oriented.getWidth(), oriented.getHeight(), preset);
            Bitmap raw = Bitmap.createBitmap(target.getWidth(), target.getHeight(), Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(raw);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
            Rect src = new Rect(crop.getLeft(), crop.getTop(), crop.getRight(), crop.getBottom());
            Rect dst = new Rect(0, 0, target.getWidth(), target.getHeight());
            canvas.drawBitmap(oriented, src, dst, paint);
            return raw;
        } finally {
            if (ownsOriented && oriented != null && !oriented.isRecycled()) {
                oriented.recycle();
            }
        }
    }

    private Bitmap applyStyle(Bitmap raw, FilmStyle style) {
        switch (style) {
            case CCD_2005:
                return renderCcd2005(raw);
            case WARM_FILM:
                return renderWarmFilm(raw);
            case COLD_NIGHT:
                return renderColdNight(raw);
            case HARD_BW:
                return renderHardBw(raw);
            case LOMO_CROSS:
                return renderLomoCross(raw);
            case DOUBLE_EXPOSURE:
                return renderDoubleExposure(raw, raw, false);
            default:
                throw new IllegalArgumentException("Unsupported style: " + style);
        }
    }

    private Bitmap renderCcd2005(Bitmap raw) {
        int width = raw.getWidth();
        int height = raw.getHeight();
        int[] src = pixels(raw);
        int[] dst = new int[src.length];
        int seed = random.nextInt();
        float scale = resolutionScale(width, height);
        float grainBoost = grainStrength(scale);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int index = y * width + x;
                int color = src[index];
                float r = channel(color, 16) * 0.88f;
                float g = channel(color, 8) * 1.02f;
                float b = channel(color, 0) * 1.08f;

                float luma = luma(r, g, b);
                float shadows = 1f - luma;
                r += 0.015f * shadows;
                g += 0.035f * shadows;
                b += 0.055f * shadows;

                // Punchy digital-camera contrast around mid-gray.
                r = contrast(r, 0.50f, 1.23f);
                g = contrast(g, 0.50f, 1.23f);
                b = contrast(b, 0.50f, 1.23f);

                float n = scaledNoise(x, y, seed, scale) * 0.022f * grainBoost;
                r += n;
                g += n * 0.95f;
                b += n * 1.05f;
                dst[index] = argb(color, r, g, b);
            }
        }
        Bitmap output = bitmapFromPixels(dst, width, height);
        drawDateStamp(output);
        return output;
    }

    private Bitmap renderWarmFilm(Bitmap raw) {
        int width = raw.getWidth();
        int height = raw.getHeight();
        int[] src = pixels(raw);
        int[] dst = new int[src.length];
        int seed = random.nextInt();
        float scale = resolutionScale(width, height);
        float grainBoost = grainStrength(scale);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int index = y * width + x;
                int color = src[index];
                // Golden white balance plus lifted, slightly warm blacks.
                float r = 0.055f + channel(color, 16) * 1.00f;
                float g = 0.050f + channel(color, 8) * 0.94f;
                float b = 0.045f + channel(color, 0) * 0.80f;

                r = mix(r, smoothstep(0f, 1f, r), 0.12f);
                g = mix(g, smoothstep(0f, 1f, g), 0.12f);
                b = mix(b, smoothstep(0f, 1f, b), 0.12f);

                float grain = scaledNoise(x, y, seed, scale) * 0.036f * grainBoost;
                r += grain;
                g += grain;
                b += grain;

                float vignette = vignetteMultiplier(x, y, width, height, 0.11f, 0.40f, scale);
                dst[index] = argb(color, r * vignette, g * vignette, b * vignette);
            }
        }
        return bitmapFromPixels(dst, width, height);
    }

    private Bitmap renderColdNight(Bitmap raw) {
        int width = raw.getWidth();
        int height = raw.getHeight();
        int[] src = pixels(raw);
        int[] dst = new int[src.length];
        int seed = random.nextInt();
        float scale = resolutionScale(width, height);
        float grainBoost = grainStrength(scale);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int index = y * width + x;
                int color = src[index];
                float r = channel(color, 16) * 0.90f;
                float g = channel(color, 8) * 0.99f;
                float b = channel(color, 0) * 1.08f;

                float luma = luma(r, g, b);
                float shadow = 1f - smoothstep(0.04f, 0.56f, luma);
                r -= 0.040f * shadow;
                g += 0.100f * shadow;
                b += 0.135f * shadow;

                r = contrast(r, 0.46f, 1.16f);
                g = contrast(g, 0.46f, 1.16f);
                b = contrast(b, 0.46f, 1.16f);

                // Warm reddish halation only where luminance approaches clipping.
                float glow = smoothstep(0.62f, 0.96f, luma);
                r += 0.23f * glow;
                g += 0.060f * glow;
                b += 0.015f * glow;

                float grain = scaledNoise(x, y, seed, scale) * 0.018f * grainBoost;
                r += grain;
                g += grain;
                b += grain;

                float vignette = vignetteMultiplier(x, y, width, height, 0.23f, 0.30f, scale);
                dst[index] = argb(color, r * vignette, g * vignette, b * vignette);
            }
        }
        return bitmapFromPixels(dst, width, height);
    }

    private Bitmap renderHardBw(Bitmap raw) {
        int width = raw.getWidth();
        int height = raw.getHeight();
        int[] src = pixels(raw);
        int[] dst = new int[src.length];
        int seed = random.nextInt();
        float scale = resolutionScale(width, height);
        float grainBoost = grainStrength(scale);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int index = y * width + x;
                int color = src[index];
                float value = luma(channel(color, 16), channel(color, 8), channel(color, 0));
                value = contrast(value, 0.48f, 1.56f);
                value = mix(value, smoothstep(0f, 1f, value), 0.58f);

                float grain = scaledNoise(x, y, seed, scale) * 0.11f * grainBoost
                        * (0.55f + 0.45f * (1f - clamp01(value)));
                value = clamp01(value + grain);
                float vignette = vignetteMultiplier(x, y, width, height, 0.32f, 0.28f, scale);
                value *= vignette;

                int gray = toByte(value);
                dst[index] = (color & 0xFF000000) | (gray << 16) | (gray << 8) | gray;
            }
        }
        return bitmapFromPixels(dst, width, height);
    }

    private Bitmap renderLomoCross(Bitmap raw) {
        int width = raw.getWidth();
        int height = raw.getHeight();
        int[] src = pixels(raw);
        int[] dst = new int[src.length];
        int seed = random.nextInt();
        float scale = resolutionScale(width, height);
        float grainBoost = grainStrength(scale);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int index = y * width + x;
                int color = src[index];
                float r = channel(color, 16);
                float g = channel(color, 8);
                float b = channel(color, 0);

                // Cross-processed saturation boost around luminance.
                float luma = luma(r, g, b);
                float saturation = 1.40f;
                r = luma + (r - luma) * saturation;
                g = luma + (g - luma) * saturation;
                b = luma + (b - luma) * saturation;

                float shadow = (float) Math.pow(clamp01(1f - luma), 1.6f);
                float highlight = (float) Math.pow(clamp01(luma), 1.5f);
                r += -0.025f * shadow + 0.155f * highlight;
                g += 0.115f * shadow - 0.055f * highlight;
                b += -0.015f * shadow + 0.075f * highlight;

                r = contrast(r, 0.46f, 1.22f);
                g = contrast(g, 0.46f, 1.22f);
                b = contrast(b, 0.46f, 1.24f);

                float grain = scaledNoise(x, y, seed, scale) * 0.028f * grainBoost;
                r += grain;
                g += grain;
                b += grain;

                float vignette = vignetteMultiplier(x, y, width, height, 0.62f, 0.22f, scale);
                dst[index] = argb(color, r * vignette, g * vignette, b * vignette);
            }
        }
        return bitmapFromPixels(dst, width, height);
    }

    private Bitmap renderDoubleExposure(Bitmap firstRaw, Bitmap secondRaw, boolean naturalShift) {
        int width = firstRaw.getWidth();
        int height = firstRaw.getHeight();
        Bitmap output = firstRaw.copy(Bitmap.Config.ARGB_8888, true);
        if (output == null) {
            throw new IllegalStateException("Unable to allocate double-exposure output");
        }
        try {
            Canvas canvas = new Canvas(output);
            Paint screen = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
            screen.setAlpha(Math.round(DOUBLE_EXPOSURE_BLEND_ALPHA * 255f));
            screen.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SCREEN));
            if (naturalShift) {
                // Small handheld drift between the two burst frames: mild X/Y offset, roll and
                // slight overscan so no exposed edge enters the final frame.
                float offsetX = signedFraction(0.018f, 0.045f) * width;
                float offsetY = signedFraction(0.016f, 0.040f) * height;
                float angle = signedFraction(0.8f, 2.0f);
                float scale = 1.055f + random.nextFloat() * 0.025f;
                Matrix matrix = new Matrix();
                matrix.postTranslate(-width * 0.5f, -height * 0.5f);
                matrix.postScale(scale, scale);
                matrix.postRotate(angle);
                matrix.postTranslate(width * 0.5f + offsetX, height * 0.5f + offsetY);
                canvas.drawBitmap(secondRaw, matrix, screen);
            } else {
                // LIVE pair is already framed as one composition: clean registered SCREEN blend.
                canvas.drawBitmap(secondRaw, 0f, 0f, screen);
            }

            drawLightLeak(canvas, width, height);
            return output;
        } catch (RuntimeException error) {
            output.recycle();
            throw error;
        }
    }

    private void drawLightLeak(Canvas canvas, int width, int height) {
        int side = random.nextInt(4);
        float span = 0.28f + random.nextFloat() * 0.13f;
        float x0;
        float y0;
        float x1;
        float y1;
        switch (side) {
            case 0: // left edge
                x0 = 0f;
                y0 = 0f;
                x1 = width * span;
                y1 = height * 0.20f;
                break;
            case 1: // right edge
                x0 = width;
                y0 = 0f;
                x1 = width * (1f - span);
                y1 = height * 0.20f;
                break;
            case 2: // top edge
                x0 = 0f;
                y0 = 0f;
                x1 = width * 0.20f;
                y1 = height * span;
                break;
            default: // bottom edge
                x0 = 0f;
                y0 = height;
                x1 = width * 0.20f;
                y1 = height * (1f - span);
                break;
        }

        LinearGradient gradient = new LinearGradient(
                x0, y0, x1, y1,
                new int[]{0x99FF6A2E, 0x40FFAE58, 0x00FF8A3D},
                new float[]{0f, 0.42f, 1f},
                Shader.TileMode.CLAMP);
        Paint leak = new Paint(Paint.ANTI_ALIAS_FLAG);
        leak.setShader(gradient);
        leak.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SCREEN));
        canvas.drawRect(0f, 0f, width, height, leak);
    }

    private void drawDateStamp(Bitmap output) {
        String date = new SimpleDateFormat("''yy MM dd", Locale.US).format(new Date());
        float scale = resolutionScale(output.getWidth(), output.getHeight());
        Canvas canvas = new Canvas(output);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(0xFFFF6B00);
        paint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        paint.setTextSize(Math.max(16f * scale, output.getWidth() * 0.040f));
        paint.setTextAlign(Paint.Align.RIGHT);
        paint.setShadowLayer(5f * scale, 0f, 0f, 0xCCFF6B00);

        float paddingX = output.getWidth() * 0.035f;
        float paddingY = output.getHeight() * 0.032f;
        Paint.FontMetrics metrics = paint.getFontMetrics();
        float baseline = output.getHeight() - paddingY - metrics.descent;
        canvas.drawText(date, output.getWidth() - paddingX, baseline, paint);
    }

    private static int[] pixels(Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int[] pixels = new int[width * height];
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
        return pixels;
    }

    private static Bitmap bitmapFromPixels(int[] pixels, int width, int height) {
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height);
        return bitmap;
    }

    private static float channel(int color, int shift) {
        return ((color >> shift) & 0xFF) / 255f;
    }

    private static int argb(int original, float r, float g, float b) {
        return (original & 0xFF000000)
                | (toByte(r) << 16)
                | (toByte(g) << 8)
                | toByte(b);
    }

    private static int toByte(float value) {
        return Math.round(clamp01(value) * 255f);
    }

    private static float clamp01(float value) {
        if (value <= 0f) {
            return 0f;
        }
        if (value >= 1f) {
            return 1f;
        }
        return value;
    }

    private static float luma(float r, float g, float b) {
        return 0.299f * r + 0.587f * g + 0.114f * b;
    }

    private static float contrast(float value, float pivot, float amount) {
        return (value - pivot) * amount + pivot;
    }

    private static float mix(float first, float second, float amount) {
        return first + (second - first) * amount;
    }

    private static float smoothstep(float edge0, float edge1, float value) {
        float t = clamp01((value - edge0) / (edge1 - edge0));
        return t * t * (3f - 2f * t);
    }

    private static float resolutionScale(int width, int height) {
        return Math.max(1f, Math.min(width, height) / 480f);
    }

    private static float grainStrength(float resolutionScale) {
        return 0.85f + 0.15f * resolutionScale;
    }

    /**
     * Bilinear noise sampled in resolution-scaled coordinates so film grain has the same visual
     * size/density relative to the frame at 480P, 720P and 1080P.
     */
    private static float scaledNoise(int x, int y, int seed, float scale) {
        if (scale <= 1.0001f) {
            return noise(x, y, seed);
        }
        float sx = x / scale;
        float sy = y / scale;
        int x0 = (int) Math.floor(sx);
        int y0 = (int) Math.floor(sy);
        float fx = sx - x0;
        float fy = sy - y0;
        float n00 = noise(x0, y0, seed);
        float n10 = noise(x0 + 1, y0, seed);
        float n01 = noise(x0, y0 + 1, seed);
        float n11 = noise(x0 + 1, y0 + 1, seed);
        float top = n00 + (n10 - n00) * fx;
        float bottom = n01 + (n11 - n01) * fx;
        return top + (bottom - top) * fy;
    }

    private static float vignetteMultiplier(int x, int y, int width, int height,
                                            float strength, float inner, float resolutionScale) {
        float halfW = Math.max(1f, (width - 1) * 0.5f);
        float halfH = Math.max(1f, (height - 1) * 0.5f);
        float nx = (x - halfW) / halfW;
        float ny = (y - halfH) / halfH;
        float distance = (float) Math.sqrt((nx * nx + ny * ny) * 0.5f);
        float scaledStrength = strength * (0.92f + 0.08f * resolutionScale);
        return 1f - scaledStrength * smoothstep(inner, 1f, distance);
    }

    private static float noise(int x, int y, int seed) {
        int n = x * 374761393 + y * 668265263 + seed * 1274126177;
        n = (n ^ (n >>> 13)) * 1274126177;
        n ^= (n >>> 16);
        return ((n & 0xFFFF) / 65535f) * 2f - 1f;
    }

    private float signedFraction(float minMagnitude, float maxMagnitude) {
        float magnitude = minMagnitude + random.nextFloat() * (maxMagnitude - minMagnitude);
        return random.nextBoolean() ? magnitude : -magnitude;
    }
}
