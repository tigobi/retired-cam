package com.example.retiredcam.camera;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.Log;

import com.example.retiredcam.logic.BitmapUtils;
import com.example.retiredcam.logic.CameraAspectRatio;
import com.example.retiredcam.logic.CropMath;
import com.example.retiredcam.logic.FilmStyle;
import com.example.retiredcam.logic.HighlightBloomStyle;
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
    private static final int GRAIN_TILE_SIZE = 256;
    private static Bitmap monoGrainTile;
    private static Bitmap chromaGrainTile;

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
     * Processes an already decoded bitmap through the single-pass geometry/color stage and optics.
     * The source bitmap remains owned by the caller.
     */
    public Bitmap process(Bitmap source, int rotationDegrees, boolean mirrorHorizontally,
                          FilmStyle style, ResolutionPreset preset) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(style, "style");
        Objects.requireNonNull(preset, "preset");
        Bitmap framed = null;
        try {
            if (style.isDoubleExposure()) {
                framed = frameBitmap(source, rotationDegrees, mirrorHorizontally,
                        style.getAspectRatio(), preset, null);
                return renderDoubleExposure(framed, framed);
            }
            framed = frameBitmap(source, rotationDegrees, mirrorHorizontally,
                    style.getAspectRatio(), preset, style);
            Bitmap result = applyOptics(framed, style);
            framed = null;
            return result;
        } finally {
            recycleBitmap(framed);
        }
    }

    /**
     * Fast capture entry point: subsampled JPEG decode, single-pass geometry + base color matrix,
     * immediate source recycle, then cached optical effects.
     */
    public Bitmap processJpeg(byte[] jpegBytes, int rotationDegrees, boolean mirrorHorizontally,
                              FilmStyle style, ResolutionPreset preset) {
        Objects.requireNonNull(jpegBytes, "jpegBytes");
        Objects.requireNonNull(style, "style");
        Objects.requireNonNull(preset, "preset");
        Bitmap decoded = null;
        Bitmap framed = null;
        try {
            decoded = decodeJpegSubsampled(jpegBytes, preset);
            if (style.isDoubleExposure()) {
                framed = frameBitmap(decoded, rotationDegrees, mirrorHorizontally,
                        style.getAspectRatio(), preset, null);
                recycleBitmap(decoded);
                decoded = null;
                return renderDoubleExposure(framed, framed);
            }
            framed = frameBitmap(decoded, rotationDegrees, mirrorHorizontally,
                    style.getAspectRatio(), preset, style);
            recycleBitmap(decoded);
            decoded = null;
            Bitmap result = applyOptics(framed, style);
            framed = null;
            return result;
        } finally {
            recycleBitmap(framed);
            recycleBitmap(decoded);
        }
    }

    /**
     * Decodes and processes both JPEG frames of the automatic HOLGA 2x burst as one background job.
     */
    public Bitmap processDoubleExposureJpeg(byte[] firstJpeg, int firstRotationDegrees,
                                            byte[] secondJpeg, int secondRotationDegrees,
                                            boolean mirrorHorizontally, ResolutionPreset preset) {
        Objects.requireNonNull(firstJpeg, "firstJpeg");
        Objects.requireNonNull(secondJpeg, "secondJpeg");
        Objects.requireNonNull(preset, "preset");
        Bitmap firstDecoded = null;
        Bitmap secondDecoded = null;
        Bitmap firstFramed = null;
        Bitmap secondFramed = null;
        try {
            // Peak memory stays at one subsampled JPEG + two output-sized frames:
            // frame and recycle each decode before touching the next JPEG.
            firstDecoded = decodeJpegSubsampled(firstJpeg, preset);
            firstFramed = frameBitmap(firstDecoded, firstRotationDegrees, mirrorHorizontally,
                    FilmStyle.HOLGA_2X.getAspectRatio(), preset, null);
            recycleBitmap(firstDecoded);
            firstDecoded = null;
            secondDecoded = decodeJpegSubsampled(secondJpeg, preset);
            secondFramed = frameBitmap(secondDecoded, secondRotationDegrees, mirrorHorizontally,
                    FilmStyle.HOLGA_2X.getAspectRatio(), preset, null);
            recycleBitmap(secondDecoded);
            secondDecoded = null;
            return renderDoubleExposure(firstFramed, secondFramed);
        } finally {
            recycleBitmap(secondFramed);
            recycleBitmap(firstFramed);
            recycleBitmap(secondDecoded);
            recycleBitmap(firstDecoded);
        }
    }

    private Bitmap decodeJpegSubsampled(byte[] jpegBytes, ResolutionPreset preset) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.length, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw new IllegalArgumentException("Unable to decode JPEG bounds");
        }
        int inSampleSize = BitmapUtils.calculateInSampleSize(
                bounds.outWidth, bounds.outHeight, preset.getPortraitHeight());
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = inSampleSize;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap decoded = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.length, options);
        if (decoded == null) {
            throw new IllegalArgumentException("Unable to decode JPEG");
        }
        return decoded;
    }

    /**
     * Normalizes one captured frame into an in-memory raw exposure at the active output preset.
     * The returned ARGB_8888 bitmap is owned by the caller.
     */
    public Bitmap normalizeRaw(Bitmap source, int rotationDegrees, boolean mirrorHorizontally,
                               ResolutionPreset preset) {
        return normalizeRaw(source, rotationDegrees, mirrorHorizontally, preset,
                CameraAspectRatio.RATIO_4_3);
    }

    public Bitmap normalizeRaw(Bitmap source, int rotationDegrees, boolean mirrorHorizontally,
                               ResolutionPreset preset, CameraAspectRatio aspectRatio) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(preset, "preset");
        Objects.requireNonNull(aspectRatio, "aspectRatio");
        if (source.isRecycled()) {
            throw new IllegalArgumentException("Cannot normalize a recycled bitmap");
        }
        return frameBitmap(source, rotationDegrees, mirrorHorizontally, aspectRatio, preset, null);
    }

    /**
     * Blends two freshly captured, already-normalized exposures with a clean SCREEN/alpha composite
     * and a subtle warm edge light leak. The inputs stay owned by the caller.
     */
    public Bitmap processDoubleExposure(Bitmap firstRaw, Bitmap secondRaw) {
        Objects.requireNonNull(firstRaw, "firstRaw");
        Objects.requireNonNull(secondRaw, "secondRaw");
        if (firstRaw.isRecycled() || secondRaw.isRecycled()) {
            throw new IllegalArgumentException("Cannot blend recycled exposures");
        }
        if (firstRaw.getWidth() != secondRaw.getWidth()
                || firstRaw.getHeight() != secondRaw.getHeight()) {
            throw new IllegalArgumentException("Exposures must share output dimensions");
        }
        return renderDoubleExposure(firstRaw, secondRaw);
    }

    /**
     * Single Canvas drawBitmap pass combining EXIF rotation, optional mirroring, aspect crop,
     * output scaling, and (when colorStyle is non-null) the style's base ColorMatrix.
     */
    private Bitmap frameBitmap(Bitmap source, int rotationDegrees, boolean mirrorHorizontally,
                               CameraAspectRatio aspectRatio, ResolutionPreset preset,
                               FilmStyle colorStyle) {
        int sourceWidth = source.getWidth();
        int sourceHeight = source.getHeight();
        int rotation = ((rotationDegrees % 360) + 360) % 360;
        Matrix matrix = new Matrix();
        if (rotation != 0) {
            matrix.postRotate(rotation, sourceWidth * 0.5f, sourceHeight * 0.5f);
        }
        RectF bounds = new RectF(0f, 0f, sourceWidth, sourceHeight);
        matrix.mapRect(bounds);
        if (mirrorHorizontally) {
            matrix.postScale(-1f, 1f, bounds.centerX(), bounds.centerY());
        }
        int orientedWidth = Math.round(bounds.width());
        int orientedHeight = Math.round(bounds.height());
        CropMath.CropRect crop = aspectRatio.centerCrop(orientedWidth, orientedHeight);
        boolean landscape = orientedWidth > orientedHeight;
        CropMath.Dimensions target = aspectRatio.targetDimensions(landscape, preset);

        RectF sourceCrop = new RectF(
                bounds.left + crop.getLeft(),
                bounds.top + crop.getTop(),
                bounds.left + crop.getRight(),
                bounds.top + crop.getBottom());
        RectF mappedCrop = new RectF();
        matrix.mapRect(mappedCrop, sourceCrop);
        Matrix finalMatrix = new Matrix(matrix);
        finalMatrix.postTranslate(-mappedCrop.left, -mappedCrop.top);
        finalMatrix.postScale(
                target.getWidth() / mappedCrop.width(),
                target.getHeight() / mappedCrop.height());

        Bitmap framed = Bitmap.createBitmap(
                target.getWidth(), target.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(framed);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        if (colorStyle != null && !colorStyle.isDoubleExposure()) {
            paint.setColorFilter(baseColorFilter(colorStyle));
        }
        canvas.drawBitmap(source, finalMatrix, paint);
        return framed;
    }

    private static ColorMatrixColorFilter baseColorFilter(FilmStyle style) {
        float rGain;
        float gGain;
        float bGain;
        float saturation;
        float contrast;
        float liftR;
        float liftG;
        float liftB;
        switch (style) {
            case GR_IIIX:
                rGain = 1.00f; gGain = 1.00f; bGain = 1.00f;
                saturation = 0.00f; contrast = 1.38f;
                liftR = 0.000f; liftG = 0.000f; liftB = 0.000f;
                break;
            case CONTAX_T2:
                rGain = 1.07f; gGain = 1.00f; bGain = 0.85f;
                saturation = 1.10f; contrast = 1.06f;
                liftR = 0.055f; liftG = 0.051f; liftB = 0.043f;
                break;
            case POLAROID_SX70:
                rGain = 1.00f; gGain = 1.00f; bGain = 1.00f;
                saturation = 0.84f; contrast = 0.90f;
                liftR = 0.080f; liftG = 0.100f; liftB = 0.104f;
                break;
            case CINE_800T:
                rGain = 1.04f; gGain = 1.01f; bGain = 0.94f;
                saturation = 1.08f; contrast = 1.18f;
                liftR = 0.000f; liftG = 0.025f; liftB = 0.065f;
                break;
            case CCD_2005:
                rGain = 1.06f; gGain = 1.02f; bGain = 1.07f;
                saturation = 1.24f; contrast = 1.20f;
                liftR = 0.010f; liftG = 0.025f; liftB = 0.045f;
                break;
            case HOLGA_2X:
            default:
                rGain = 1.00f; gGain = 1.00f; bGain = 1.00f;
                saturation = 1.00f; contrast = 1.00f;
                liftR = 0.000f; liftG = 0.000f; liftB = 0.000f;
                break;
        }
        float lr = 0.213f;
        float lg = 0.715f;
        float lb = 0.072f;
        float a = lr * (1f - saturation);
        float b = lg * (1f - saturation);
        float c = lb * (1f - saturation);
        float baseOffset = 128f * (1f - contrast);
        float[] matrix = {
                contrast * rGain * (a + saturation), contrast * rGain * b, contrast * rGain * c, 0f,
                baseOffset + liftR * 255f,
                contrast * gGain * a, contrast * gGain * (b + saturation), contrast * gGain * c, 0f,
                baseOffset + liftG * 255f,
                contrast * bGain * a, contrast * bGain * b, contrast * bGain * (c + saturation), 0f,
                baseOffset + liftB * 255f,
                0f, 0f, 0f, 1f, 0f
        };
        return new ColorMatrixColorFilter(new ColorMatrix(matrix));
    }

    private Bitmap applyOptics(Bitmap framed, FilmStyle style) {
        switch (style) {
            case GR_IIIX:
                applyVignette(framed, 0.18f, 0.36f);
                applyGrain(framed, 0.032f, false);
                return framed;
            case CONTAX_T2:
                applyVignette(framed, 0.14f, 0.40f);
                applyGrain(framed, 0.030f, false);
                applyHighlightBloom(framed, HighlightBloomStyle.WARM_PRO_MIST);
                drawDateStamp(framed, FilmStyle.DateStampStyle.QUARTZ);
                return framed;
            case POLAROID_SX70:
                applyVignette(framed, 0.22f, 0.30f);
                applyGrain(framed, 0.040f, false);
                applyHighlightBloom(framed, HighlightBloomStyle.INSTANT_GLOW);
                return framed;
            case CINE_800T:
                applyVignette(framed, 0.22f, 0.28f);
                applyGrain(framed, 0.018f, false);
                applyHighlightBloom(framed, HighlightBloomStyle.RED_HALATION);
                return framed;
            case CCD_2005:
                applyVignette(framed, 0.08f, 0.48f);
                applyGrain(framed, 0.022f, true);
                applyHighlightBloom(framed, HighlightBloomStyle.CCD_SPECULAR);
                drawDateStamp(framed, FilmStyle.DateStampStyle.DIGITAL);
                return framed;
            case HOLGA_2X:
            default:
                applyHolgaGradeInPlace(framed);
                applyGrain(framed, 0.050f, false);
                drawHolgaEdgeLeak(new Canvas(framed), framed.getWidth(), framed.getHeight());
                return framed;
        }
    }

    private void applyVignette(Bitmap image, float strength, float inner) {
        int width = image.getWidth();
        int height = image.getHeight();
        int[] src = pixels(image);
        int[] dst = new int[src.length];
        float scale = resolutionScale(width, height);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int index = y * width + x;
                int color = src[index];
                float vignette = vignetteMultiplier(x, y, width, height, strength, inner, scale);
                dst[index] = argb(color,
                        channel(color, 16) * vignette,
                        channel(color, 8) * vignette,
                        channel(color, 0) * vignette);
            }
        }
        image.setPixels(dst, 0, width, 0, 0, width, height);
    }

    /**
     * Fast pure-CPU optical bloom / halation. Extracts highlights from a 1/8-resolution copy,
     * optionally blurs through a 1/18 copy for wide soft glow, then screens the result back onto
     * the processed frame. All intermediate bitmaps are recycled.
     */
    private void applyHighlightBloom(Bitmap output, HighlightBloomStyle style) {
        if (style == null || style.getMode() == HighlightBloomStyle.Mode.NONE
                || style.getAlpha() <= 0f) {
            return;
        }
        int width = output.getWidth();
        int height = output.getHeight();
        int smallWidth = Math.max(16, width / 8);
        int smallHeight = Math.max(16, height / 8);
        Bitmap small = null;
        Bitmap wideSmall = null;
        Bitmap core = null;
        Bitmap wide = null;
        try {
            small = Bitmap.createBitmap(smallWidth, smallHeight, Bitmap.Config.ARGB_8888);
            Paint filter = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
            new Canvas(small).drawBitmap(
                    output, null, new Rect(0, 0, smallWidth, smallHeight), filter);

            int[] smallPixels = pixels(small);
            int tint = style.getTintColor();
            int tintR = (tint >> 16) & 0xFF;
            int tintG = (tint >> 8) & 0xFF;
            int tintB = tint & 0xFF;
            int threshold = style.getThreshold();
            float denominator = Math.max(1f, 255f - threshold);
            boolean useGentlePower = style.getMode() == HighlightBloomStyle.Mode.DUAL_LAYER;
            boolean hasHighlights = false;
            for (int i = 0; i < smallPixels.length; i++) {
                int color = smallPixels[i];
                int r = (color >> 16) & 0xFF;
                int g = (color >> 8) & 0xFF;
                int b = color & 0xFF;
                int luminance = (54 * r + 183 * g + 19 * b) >> 8;
                if (luminance <= threshold) {
                    smallPixels[i] = 0;
                    continue;
                }
                float t = clamp01((luminance - threshold) / denominator);
                float shaped = useGentlePower ? (float) Math.pow(t, 1.3) : t * t;
                int alpha = toByte(shaped);
                if (alpha <= 0) {
                    smallPixels[i] = 0;
                    continue;
                }
                hasHighlights = true;
                smallPixels[i] = (alpha << 24) | (tintR << 16) | (tintG << 8) | tintB;
            }
            if (!hasHighlights) {
                return;
            }
            small.setPixels(smallPixels, 0, smallWidth, 0, 0, smallWidth, smallHeight);

            HighlightBloomStyle.Mode mode = style.getMode();
            if (mode == HighlightBloomStyle.Mode.TIGHT
                    || mode == HighlightBloomStyle.Mode.DUAL_LAYER) {
                core = upscaleBitmap(small, width, height, filter);
            }
            if (mode == HighlightBloomStyle.Mode.WIDE
                    || mode == HighlightBloomStyle.Mode.DUAL_LAYER) {
                int wideWidth = Math.max(16, Math.round(width / 18f));
                int wideHeight = Math.max(16, Math.round(height / 18f));
                wideSmall = Bitmap.createBitmap(
                        wideWidth, wideHeight, Bitmap.Config.ARGB_8888);
                new Canvas(wideSmall).drawBitmap(
                        small, null, new Rect(0, 0, wideWidth, wideHeight), filter);
                wide = upscaleBitmap(wideSmall, width, height, filter);
            }
            if (mode == HighlightBloomStyle.Mode.DUAL_LAYER) {
                Paint add = new Paint(Paint.ANTI_ALIAS_FLAG);
                add.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
                new Canvas(core).drawBitmap(wide, 0f, 0f, add);
                drawBloom(output, core, style.getAlpha());
            } else if (mode == HighlightBloomStyle.Mode.WIDE) {
                drawBloom(output, wide, style.getAlpha());
            } else {
                drawBloom(output, core, style.getAlpha());
            }
        } finally {
            recycleBitmap(wide);
            recycleBitmap(core);
            recycleBitmap(wideSmall);
            recycleBitmap(small);
        }
    }

    private static Bitmap upscaleBitmap(Bitmap source, int width, int height, Paint filter) {
        Bitmap target = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        new Canvas(target).drawBitmap(source, null, new Rect(0, 0, width, height), filter);
        return target;
    }

    private static void drawBloom(Bitmap output, Bitmap glow, float alpha) {
        if (glow == null) {
            return;
        }
        Paint blend = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        blend.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SCREEN));
        blend.setAlpha(Math.round(clamp01(alpha) * 255f));
        new Canvas(output).drawBitmap(glow, 0f, 0f, blend);
    }

    private static void recycleBitmap(Bitmap bitmap) {
        if (bitmap != null && !bitmap.isRecycled()) {
            bitmap.recycle();
        }
    }

    private void applyHolgaGradeInPlace(Bitmap output) {
        int width = output.getWidth();
        int height = output.getHeight();
        int[] src = pixels(output);
        int[] dst = new int[src.length];
        float scale = resolutionScale(width, height);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int index = y * width + x;
                int color = src[index];
                float r = channel(color, 16);
                float g = channel(color, 8);
                float b = channel(color, 0);
                float luma = luma(r, g, b);

                r = luma + (r - luma) * 1.22f;
                g = luma + (g - luma) * 1.22f;
                b = luma + (b - luma) * 1.22f;

                float shadow = (float) Math.pow(clamp01(1f - luma), 1.45f);
                float highlight = (float) Math.pow(clamp01(luma), 1.35f);
                r += -0.075f * shadow + 0.170f * highlight;
                g += 0.095f * shadow + 0.080f * highlight;
                b += 0.070f * shadow + 0.075f * highlight;

                r = contrast(r, 0.45f, 1.16f);
                g = contrast(g, 0.45f, 1.16f);
                b = contrast(b, 0.45f, 1.16f);

                float vignette = vignetteMultiplier(x, y, width, height, 0.48f, 0.20f, scale);
                dst[index] = argb(color, r * vignette, g * vignette, b * vignette);
            }
        }
        output.setPixels(dst, 0, width, 0, 0, width, height);
    }

    private Bitmap renderDoubleExposure(Bitmap firstRaw, Bitmap secondRaw) {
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
            // The pair is framed as one composition: clean registered SCREEN blend.
            canvas.drawBitmap(secondRaw, 0f, 0f, screen);

            applyHolgaGradeInPlace(output);
            applyGrain(output, 0.050f, false);
            drawHolgaEdgeLeak(canvas, width, height);
            return output;
        } catch (RuntimeException error) {
            output.recycle();
            throw error;
        }
    }

    private void drawHolgaEdgeLeak(Canvas canvas, int width, int height) {
        boolean fromLeft = random.nextBoolean();
        float span = 0.18f + random.nextFloat() * 0.10f;
        float edgeX = fromLeft ? 0f : width;
        float innerX = fromLeft ? width * span : width * (1f - span);
        LinearGradient gradient = new LinearGradient(
                edgeX, 0f, innerX, 0f,
                new int[]{0x59FF4D1A, 0x26FF9E2C, 0x00000000},
                new float[]{0f, 0.45f, 1f},
                Shader.TileMode.CLAMP);
        Paint leak = new Paint(Paint.ANTI_ALIAS_FLAG);
        leak.setShader(gradient);
        leak.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SCREEN));
        canvas.drawRect(0f, 0f, width, height, leak);
    }

    private void drawDateStamp(Bitmap output, FilmStyle.DateStampStyle dateStampStyle) {
        if (dateStampStyle == FilmStyle.DateStampStyle.NONE) {
            return;
        }
        String pattern = dateStampStyle == FilmStyle.DateStampStyle.DIGITAL
                ? "yyyy/MM/dd" : "''yy MM dd";
        int color = dateStampStyle == FilmStyle.DateStampStyle.DIGITAL
                ? 0xFFFFB020 : 0xFFFF7A1A;
        int glowColor = dateStampStyle == FilmStyle.DateStampStyle.DIGITAL
                ? 0xCCFFB020 : 0x99FF7A1A;
        String date = new SimpleDateFormat(pattern, Locale.US).format(new Date());
        float scale = resolutionScale(output.getWidth(), output.getHeight());
        Canvas canvas = new Canvas(output);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(color);
        paint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        paint.setTextSize(Math.max(16f * scale, output.getWidth() * 0.040f));
        paint.setTextAlign(Paint.Align.RIGHT);
        paint.setShadowLayer((dateStampStyle == FilmStyle.DateStampStyle.DIGITAL
                ? 4f : 6f) * scale, 0f, 0f, glowColor);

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

    private void applyGrain(Bitmap output, float baseStrength, boolean chroma) {
        int width = output.getWidth();
        int height = output.getHeight();
        float scale = resolutionScale(width, height);
        int alpha = toByte(clamp01(baseStrength * grainStrength(scale) * 4f));
        if (alpha <= 0) {
            return;
        }
        Bitmap tile = chroma ? getChromaGrainTile() : getMonoGrainTile();
        if (tile == null || tile.isRecycled()) {
            return;
        }
        BitmapShader shader = new BitmapShader(
                tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        Matrix matrix = new Matrix();
        matrix.setTranslate(random.nextInt(GRAIN_TILE_SIZE), random.nextInt(GRAIN_TILE_SIZE));
        shader.setLocalMatrix(matrix);
        Paint grainPaint = new Paint();
        grainPaint.setShader(shader);
        grainPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.OVERLAY));
        grainPaint.setAlpha(alpha);
        new Canvas(output).drawRect(0f, 0f, width, height, grainPaint);
    }

    private static synchronized Bitmap getMonoGrainTile() {
        if (monoGrainTile == null || monoGrainTile.isRecycled()) {
            monoGrainTile = createGrainTile(false, 0x51A7C0DEL);
        }
        return monoGrainTile;
    }

    private static synchronized Bitmap getChromaGrainTile() {
        if (chromaGrainTile == null || chromaGrainTile.isRecycled()) {
            chromaGrainTile = createGrainTile(true, 0xCCD2005L);
        }
        return chromaGrainTile;
    }

    private static Bitmap createGrainTile(boolean chroma, long seed) {
        int count = GRAIN_TILE_SIZE * GRAIN_TILE_SIZE;
        int[] pixels = new int[count];
        Random tileRandom = new Random(seed);
        for (int i = 0; i < count; i++) {
            int r;
            int g;
            int b;
            if (chroma) {
                r = tileRandom.nextInt(256);
                g = tileRandom.nextInt(256);
                b = tileRandom.nextInt(256);
            } else {
                r = tileRandom.nextInt(256);
                g = r;
                b = r;
            }
            pixels[i] = 0xFF000000 | (r << 16) | (g << 8) | b;
        }
        Bitmap tile = Bitmap.createBitmap(
                GRAIN_TILE_SIZE, GRAIN_TILE_SIZE, Bitmap.Config.ARGB_8888);
        tile.setPixels(pixels, 0, GRAIN_TILE_SIZE, 0, 0, GRAIN_TILE_SIZE, GRAIN_TILE_SIZE);
        return tile;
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

}
