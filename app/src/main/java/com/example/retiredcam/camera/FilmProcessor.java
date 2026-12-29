package com.example.retiredcam.camera;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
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
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Objects;
import java.util.Random;

/**
 * Normalizes camera frames to the selected 4:3/3:4 resolution (480P, 720P or 1080P) and applies
 * one of six film looks. All pixel effects are local Canvas/Java so no external imaging library is needed.
 */
public final class FilmProcessor {
    public static final String CACHE_FILE_NAME = "last_raw_frame.jpg";
    public static final int OUTPUT_JPEG_QUALITY = 84;
    private static final int CACHE_JPEG_QUALITY = 95;
    private static final String TAG = "FilmProcessor";

    private final File cacheDir;
    private final Random random;

    public FilmProcessor(File cacheDir) {
        this(cacheDir, new Random());
    }

    FilmProcessor(File cacheDir, Random random) {
        this.cacheDir = Objects.requireNonNull(cacheDir, "cacheDir");
        this.random = Objects.requireNonNull(random, "random");
    }

    /**
     * Backwards-compatible 480P entry point.
     */
    public Bitmap process(Bitmap source, int rotationDegrees, boolean mirrorHorizontally, FilmStyle style) {
        return process(source, rotationDegrees, mirrorHorizontally, style, ResolutionPreset.P480);
    }

    /**
     * Runs the complete pre-save pipeline: orientation, front-camera mirroring, 3:4/4:3 center crop,
     * scaling to the selected preset, selected effect, and raw-frame cache update. The source
     * bitmap remains owned by the caller; the returned bitmap is a new mutable bitmap.
     */
    public Bitmap process(Bitmap source, int rotationDegrees, boolean mirrorHorizontally,
                          FilmStyle style, ResolutionPreset preset) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(style, "style");
        Objects.requireNonNull(preset, "preset");
        if (source.isRecycled()) {
            throw new IllegalArgumentException("Cannot process a recycled bitmap");
        }

        Bitmap raw = null;
        Bitmap previous = null;
        Bitmap result = null;
        boolean successful = false;
        try {
            raw = normalize(source, rotationDegrees, mirrorHorizontally, preset);
            if (style == FilmStyle.DOUBLE_EXPOSURE) {
                // The old frame must be read before this shot overwrites the cache.
                previous = loadPreviousRaw(raw.getWidth(), raw.getHeight());
            }
            result = applyStyle(raw, style, previous);
            writeRawCache(raw);
            successful = true;
            return result;
        } finally {
            if (!successful && result != null && !result.isRecycled()) {
                result.recycle();
            }
            if (previous != null && !previous.isRecycled()) {
                previous.recycle();
            }
            if (raw != null && !raw.isRecycled()) {
                raw.recycle();
            }
        }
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

    private Bitmap applyStyle(Bitmap raw, FilmStyle style, Bitmap previous) {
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
                return renderDoubleExposure(raw, previous);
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

    private Bitmap renderDoubleExposure(Bitmap raw, Bitmap previous) {
        int width = raw.getWidth();
        int height = raw.getHeight();
        Bitmap output = raw.copy(Bitmap.Config.ARGB_8888, true);
        if (output == null) {
            throw new IllegalStateException("Unable to allocate double-exposure output");
        }
        Bitmap layer = null;
        try {
            layer = renderGhostLayer(raw, previous);
            Canvas canvas = new Canvas(output);
            Paint screen = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
            screen.setAlpha(225);
            screen.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SCREEN));
            canvas.drawBitmap(layer, 0f, 0f, screen);

            drawLightLeak(canvas, width, height);
            return output;
        } catch (RuntimeException error) {
            output.recycle();
            throw error;
        } finally {
            if (layer != null && !layer.isRecycled()) {
                layer.recycle();
            }
        }
    }

    private Bitmap renderGhostLayer(Bitmap raw, Bitmap previous) {
        int width = raw.getWidth();
        int height = raw.getHeight();
        boolean fallback = previous == null;
        Bitmap second = fallback ? raw : previous;

        // Independent 5-12% X/Y displacement and a 1-3 degree roll.
        float offsetX = signedFraction(0.05f, 0.12f) * width;
        float offsetY = signedFraction(0.05f, 0.12f) * height;
        float angle = signedFraction(1f, 3f);
        float scale = fallback ? 1.05f + random.nextFloat() * 0.04f : 1f;

        Bitmap layer = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(layer);
        Matrix matrix = new Matrix();
        matrix.postTranslate(-width * 0.5f, -height * 0.5f);
        matrix.postScale(scale, scale);
        matrix.postRotate(angle);
        matrix.postTranslate(width * 0.5f + offsetX, height * 0.5f + offsetY);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        canvas.drawBitmap(second, matrix, paint);
        return layer;
    }

    private void drawLightLeak(Canvas canvas, int width, int height) {
        int side = random.nextInt(4);
        float span = 0.34f + random.nextFloat() * 0.15f;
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
                new int[]{0xCCFF4A1F, 0x66FF7A1F, 0x00FF4A1F},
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

    private Bitmap loadPreviousRaw(int targetWidth, int targetHeight) {
        File file = new File(cacheDir, CACHE_FILE_NAME);
        if (!file.isFile() || file.length() == 0L) {
            return null;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap decoded;
        try {
            decoded = BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        } catch (RuntimeException error) {
            Log.w(TAG, "Unable to decode cached raw frame", error);
            return null;
        }
        if (decoded == null) {
            return null;
        }
        if (decoded.getWidth() == targetWidth && decoded.getHeight() == targetHeight) {
            return decoded;
        }
        Bitmap scaled = Bitmap.createScaledBitmap(decoded, targetWidth, targetHeight, true);
        if (scaled != decoded) {
            decoded.recycle();
        }
        return scaled;
    }

    private void writeRawCache(Bitmap raw) {
        boolean created = cacheDir.isDirectory() || cacheDir.mkdirs();
        if (!created) {
            Log.w(TAG, "Unable to create cache directory: " + cacheDir);
            return;
        }
        File target = new File(cacheDir, CACHE_FILE_NAME);
        File temp = new File(cacheDir, CACHE_FILE_NAME + ".tmp");
        try {
            if (temp.exists() && !temp.delete()) {
                Log.w(TAG, "Unable to remove stale cache temp file");
            }
            try (FileOutputStream out = new FileOutputStream(temp)) {
                if (!raw.compress(Bitmap.CompressFormat.JPEG, CACHE_JPEG_QUALITY, out)) {
                    throw new IOException("Bitmap.compress returned false");
                }
                out.flush();
            }
            if (target.exists() && !target.delete()) {
                // A failed delete is handled by the fallback copy below.
                Log.w(TAG, "Unable to replace old cache file atomically");
            }
            if (!temp.renameTo(target)) {
                try (FileOutputStream out = new FileOutputStream(target)) {
                    if (!raw.compress(Bitmap.CompressFormat.JPEG, CACHE_JPEG_QUALITY, out)) {
                        throw new IOException("Fallback cache compress returned false");
                    }
                    out.flush();
                }
            }
        } catch (IOException | RuntimeException error) {
            Log.w(TAG, "Unable to persist raw frame cache", error);
        } finally {
            if (temp.exists() && !temp.delete()) {
                Log.w(TAG, "Unable to clean cache temp file");
            }
        }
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
