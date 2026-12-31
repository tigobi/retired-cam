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
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.util.Log;

import com.example.retiredcam.logic.BitmapUtils;
import com.example.retiredcam.logic.CameraAspectRatio;
import com.example.retiredcam.logic.CropMath;
import com.example.retiredcam.logic.DoubleExposureBlend;
import com.example.retiredcam.logic.FilmColorGrade;
import com.example.retiredcam.logic.FilmStyle;
import com.example.retiredcam.logic.FrameTransformCalculator;
import com.example.retiredcam.logic.HalfFrameLayout;
import com.example.retiredcam.logic.HeliosOptics;
import com.example.retiredcam.logic.HighlightBloomStyle;
import com.example.retiredcam.logic.LabAspectRatio;
import com.example.retiredcam.logic.ResolutionPreset;

import java.io.ByteArrayOutputStream;
import java.io.File;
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
    public static final int HALF_FRAME_JPEG_QUALITY = 95;
    private static final String LEGACY_CACHE_TEMP_FILE_NAME = LEGACY_CACHE_FILE_NAME + ".tmp";
    private static final String TAG = "FilmProcessor";
    static final float DOUBLE_EXPOSURE_GAIN = DoubleExposureBlend.DOUBLE_EXPOSURE_GAIN;
    private static final int GRAIN_TILE_SIZE = 256;
    private static final int BLOOM_PASS1_MAX_DIMENSION = 140;
    private static final int BLOOM_PASS2_MAX_DIMENSION = 56;
    private static Bitmap monoGrainTile;
    private static Bitmap chromaGrainTile;

    private final Random random;

    public FilmProcessor() {
        this(new Random());
    }

    public FilmProcessor(long seed) {
        this(new Random(seed));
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
        return process(source, rotationDegrees, mirrorHorizontally, style, preset,
                CameraAspectRatio.RATIO_4_3);
    }

    public Bitmap process(Bitmap source, int rotationDegrees, boolean mirrorHorizontally,
                          FilmStyle style, ResolutionPreset preset,
                          CameraAspectRatio aspectRatio) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(style, "style");
        Objects.requireNonNull(preset, "preset");
        Objects.requireNonNull(aspectRatio, "aspectRatio");
        Bitmap framed = null;
        try {
            if (style.isDoubleExposure()) {
                framed = frameBitmap(source, rotationDegrees, mirrorHorizontally,
                        aspectRatio, preset, null);
                return renderDoubleExposure(framed, framed);
            }
            framed = frameBitmap(source, rotationDegrees, mirrorHorizontally,
                    aspectRatio, preset, style);
            Bitmap result = applyOptics(framed, style, System.currentTimeMillis());
            framed = null;
            return result;
        } finally {
            recycleBitmap(framed);
        }
    }

    /**
     * Shared Photo Lab / camera options entry point. Uses the exact same color grade, optics,
     * stamps and HOLGA double-exposure renderer as camera captures.
     */
    public Bitmap process(Bitmap source, int rotationDegrees, boolean mirrorHorizontally,
                          FilmProcessOptions options) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(options, "options");
        FilmStyle style = Objects.requireNonNull(options.getStyle(), "style");
        ResolutionPreset preset = Objects.requireNonNull(
                options.getResolutionPreset(), "preset");
        long stampTimestamp = options.getStampTimestampMs();
        boolean stampEnabled = options.isStampEnabled();
        Bitmap secondBitmap = options.getSecondBitmap();
        Bitmap framed = null;
        Bitmap secondFramed = null;
        try {
            LabAspectRatio labAspect = options.getLabAspectRatio();
            if (style == FilmStyle.HOLGA_2X) {
                if (labAspect != null) {
                    int[] dims = labOutputDimensions(source, rotationDegrees, labAspect, preset);
                    framed = frameBitmapToDimensions(source, rotationDegrees, mirrorHorizontally,
                            dims[0], dims[1], null);
                    if (secondBitmap != null) {
                        secondFramed = frameBitmapToDimensions(
                                secondBitmap, options.getSecondRotationDegrees(),
                                options.isSecondMirrorHorizontally(), dims[0], dims[1], null);
                        return renderDoubleExposure(framed, secondFramed);
                    }
                    Bitmap result = applyOptics(
                            framed, style, stampTimestamp, stampEnabled);
                    framed = null;
                    return result;
                }
                CameraAspectRatio cameraAspect = options.getCameraAspectRatio() != null
                        ? options.getCameraAspectRatio() : CameraAspectRatio.RATIO_4_3;
                if (secondBitmap != null) {
                    framed = frameBitmap(source, rotationDegrees, mirrorHorizontally,
                            cameraAspect, preset, null);
                    secondFramed = frameBitmapToDimensions(
                            secondBitmap, options.getSecondRotationDegrees(),
                            options.isSecondMirrorHorizontally(),
                            framed.getWidth(), framed.getHeight(), null);
                    return renderDoubleExposure(framed, secondFramed);
                }
                framed = frameBitmap(source, rotationDegrees, mirrorHorizontally,
                        cameraAspect, preset, null);
                Bitmap result = applyOptics(framed, style, stampTimestamp, stampEnabled);
                framed = null;
                return result;
            }

            if (labAspect != null) {
                int[] dims = labOutputDimensions(source, rotationDegrees, labAspect, preset);
                framed = frameBitmapToDimensions(source, rotationDegrees, mirrorHorizontally,
                        dims[0], dims[1], style);
            } else {
                CameraAspectRatio cameraAspect = options.getCameraAspectRatio() != null
                        ? options.getCameraAspectRatio() : CameraAspectRatio.RATIO_4_3;
                framed = frameBitmap(source, rotationDegrees, mirrorHorizontally,
                        cameraAspect, preset, style);
            }
            Bitmap result = applyOptics(framed, style, stampTimestamp, stampEnabled);
            framed = null;
            return result;
        } finally {
            recycleBitmap(secondFramed);
            recycleBitmap(framed);
        }
    }

    private static int[] labOutputDimensions(Bitmap source, int rotationDegrees,
                                             LabAspectRatio labAspect,
                                             ResolutionPreset preset) {
        int rotation = ((rotationDegrees % 360) + 360) % 360;
        boolean swapsAxes = rotation == 90 || rotation == 270;
        int rotatedWidth = swapsAxes ? source.getHeight() : source.getWidth();
        int rotatedHeight = swapsAxes ? source.getWidth() : source.getHeight();
        boolean landscape = rotatedWidth > rotatedHeight;
        CameraAspectRatio cameraAspect = labAspect.getCameraAspectRatio();
        if (cameraAspect != null) {
            CropMath.Dimensions dims = cameraAspect.targetDimensions(landscape, preset);
            return new int[]{dims.getWidth(), dims.getHeight()};
        }
        int longEdge = preset.getPortraitHeight();
        if (landscape) {
            int outWidth = longEdge;
            int outHeight = roundToEven((double) longEdge * rotatedHeight / rotatedWidth);
            return new int[]{outWidth, outHeight};
        }
        int outHeight = longEdge;
        int outWidth = roundToEven((double) longEdge * rotatedWidth / rotatedHeight);
        return new int[]{outWidth, outHeight};
    }

    private static int roundToEven(double value) {
        int half = (int) Math.round(value * 0.5d);
        return Math.max(2, half * 2);
    }

    /**
     * Fast capture entry point: subsampled JPEG decode, single-pass geometry + base color matrix,
     * immediate source recycle, then cached optical effects.
     */
    public Bitmap processJpeg(byte[] jpegBytes, int rotationDegrees, boolean mirrorHorizontally,
                              FilmStyle style, ResolutionPreset preset) {
        return processJpeg(jpegBytes, rotationDegrees, mirrorHorizontally, style, preset,
                CameraAspectRatio.RATIO_4_3, System.currentTimeMillis());
    }

    /**
     * Fast capture entry point with the capture timestamp used by retro date/time stamps.
     */
    public Bitmap processJpeg(byte[] jpegBytes, int rotationDegrees, boolean mirrorHorizontally,
                              FilmStyle style, ResolutionPreset preset, long captureTimeMillis) {
        return processJpeg(jpegBytes, rotationDegrees, mirrorHorizontally, style, preset,
                CameraAspectRatio.RATIO_4_3, captureTimeMillis);
    }

    /**
     * Fast capture entry point with the user-selected aspect ratio and capture timestamp.
     */
    public Bitmap processJpeg(byte[] jpegBytes, int rotationDegrees, boolean mirrorHorizontally,
                              FilmStyle style, ResolutionPreset preset,
                              CameraAspectRatio aspectRatio, long captureTimeMillis) {
        Objects.requireNonNull(jpegBytes, "jpegBytes");
        Objects.requireNonNull(style, "style");
        Objects.requireNonNull(preset, "preset");
        Objects.requireNonNull(aspectRatio, "aspectRatio");
        Bitmap decoded = null;
        Bitmap framed = null;
        try {
            decoded = decodeJpegSubsampled(jpegBytes, preset, aspectRatio, rotationDegrees);
            if (style.isDoubleExposure()) {
                framed = frameBitmap(decoded, rotationDegrees, mirrorHorizontally,
                        aspectRatio, preset, null);
                recycleBitmap(decoded);
                decoded = null;
                return renderDoubleExposure(framed, framed);
            }
            framed = frameBitmap(decoded, rotationDegrees, mirrorHorizontally,
                    aspectRatio, preset, style);
            recycleBitmap(decoded);
            decoded = null;
            Bitmap result = applyOptics(framed, style, captureTimeMillis);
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
        return processDoubleExposureJpeg(firstJpeg, firstRotationDegrees, secondJpeg,
                secondRotationDegrees, mirrorHorizontally, preset, CameraAspectRatio.RATIO_4_3);
    }

    public Bitmap processDoubleExposureJpeg(byte[] firstJpeg, int firstRotationDegrees,
                                            byte[] secondJpeg, int secondRotationDegrees,
                                            boolean mirrorHorizontally, ResolutionPreset preset,
                                            CameraAspectRatio aspectRatio) {
        Objects.requireNonNull(firstJpeg, "firstJpeg");
        Objects.requireNonNull(secondJpeg, "secondJpeg");
        Objects.requireNonNull(preset, "preset");
        Objects.requireNonNull(aspectRatio, "aspectRatio");
        Bitmap firstDecoded = null;
        Bitmap secondDecoded = null;
        Bitmap firstFramed = null;
        Bitmap secondFramed = null;
        try {
            // Peak memory stays at one subsampled JPEG + two output-sized frames:
            // frame and recycle each decode before touching the next JPEG.
            firstDecoded = decodeJpegSubsampled(firstJpeg, preset, aspectRatio,
                    firstRotationDegrees);
            firstFramed = frameBitmap(firstDecoded, firstRotationDegrees, mirrorHorizontally,
                    aspectRatio, preset, null);
            recycleBitmap(firstDecoded);
            firstDecoded = null;
            secondDecoded = decodeJpegSubsampled(secondJpeg, preset, aspectRatio,
                    secondRotationDegrees);
            secondFramed = frameBitmap(secondDecoded, secondRotationDegrees, mirrorHorizontally,
                    aspectRatio, preset, null);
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

    /**
     * Returns whether a JPEG appears landscape after applying its EXIF rotation.
     */
    public static boolean isLandscapeJpeg(byte[] jpegBytes, int rotationDegrees) {
        Objects.requireNonNull(jpegBytes, "jpegBytes");
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.length, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw new IllegalArgumentException("Unable to decode JPEG bounds");
        }
        int rotation = ((rotationDegrees % 360) + 360) % 360;
        boolean swapsAxes = rotation == 90 || rotation == 270;
        int rotatedWidth = swapsAxes ? bounds.outHeight : bounds.outWidth;
        int rotatedHeight = swapsAxes ? bounds.outWidth : bounds.outHeight;
        return rotatedWidth > rotatedHeight;
    }

    /**
     * Processes one captured half-frame into the exact half-slot size for the first half's
     * orientation. Both full-orientation frames and opposite-orientation second halves are
     * center-cropped full-bleed into the slot.
     */
    public Bitmap processHalfFrameJpeg(byte[] jpegBytes, int rotationDegrees,
                                       boolean mirrorHorizontally, FilmStyle style,
                                       ResolutionPreset preset, boolean landscape,
                                       long captureTimeMillis) {
        Objects.requireNonNull(jpegBytes, "jpegBytes");
        Objects.requireNonNull(style, "style");
        Objects.requireNonNull(preset, "preset");
        HalfFrameLayout layout = HalfFrameLayout.forPreset(preset, landscape);
        Bitmap decoded = null;
        Bitmap framed = null;
        try {
            decoded = decodeJpegSubsampled(
                    jpegBytes, preset, CameraAspectRatio.RATIO_4_3, rotationDegrees);
            if (style.isDoubleExposure()) {
                framed = frameBitmapToDimensions(decoded, rotationDegrees, mirrorHorizontally,
                        layout.getHalfWidth(), layout.getHalfHeight(), null);
                recycleBitmap(decoded);
                decoded = null;
                return renderDoubleExposure(framed, framed);
            }
            framed = frameBitmapToDimensions(decoded, rotationDegrees, mirrorHorizontally,
                    layout.getHalfWidth(), layout.getHalfHeight(), style);
            recycleBitmap(decoded);
            decoded = null;
            Bitmap result = applyOptics(framed, style, captureTimeMillis);
            framed = null;
            return result;
        } finally {
            recycleBitmap(framed);
            recycleBitmap(decoded);
        }
    }

    /**
     * Processes the automatic HOLGA 2x burst directly at the half-slot resolution.
     */
    public Bitmap processHalfFrameDoubleExposureJpeg(byte[] firstJpeg, int firstRotationDegrees,
                                                     byte[] secondJpeg, int secondRotationDegrees,
                                                     boolean mirrorHorizontally,
                                                     ResolutionPreset preset,
                                                     boolean landscape) {
        Objects.requireNonNull(firstJpeg, "firstJpeg");
        Objects.requireNonNull(secondJpeg, "secondJpeg");
        Objects.requireNonNull(preset, "preset");
        HalfFrameLayout layout = HalfFrameLayout.forPreset(preset, landscape);
        Bitmap firstDecoded = null;
        Bitmap secondDecoded = null;
        Bitmap firstFramed = null;
        Bitmap secondFramed = null;
        try {
            firstDecoded = decodeJpegSubsampled(firstJpeg, preset,
                    CameraAspectRatio.RATIO_4_3, firstRotationDegrees);
            firstFramed = frameBitmapToDimensions(firstDecoded, firstRotationDegrees,
                    mirrorHorizontally, layout.getHalfWidth(), layout.getHalfHeight(), null);
            recycleBitmap(firstDecoded);
            firstDecoded = null;
            secondDecoded = decodeJpegSubsampled(secondJpeg, preset,
                    CameraAspectRatio.RATIO_4_3, secondRotationDegrees);
            secondFramed = frameBitmapToDimensions(secondDecoded, secondRotationDegrees,
                    mirrorHorizontally, layout.getHalfWidth(), layout.getHalfHeight(), null);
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

    /**
     * Stitches the stored first-half JPEG and the freshly processed second-half bitmap with a
     * matte center film-gate divider. The returned bitmap is owned by the caller.
     */
    public Bitmap stitchHalfFrameDiptych(byte[] firstHalfJpeg, Bitmap secondHalf,
                                         HalfFrameLayout layout) {
        Objects.requireNonNull(firstHalfJpeg, "firstHalfJpeg");
        Objects.requireNonNull(secondHalf, "secondHalf");
        Objects.requireNonNull(layout, "layout");
        if (secondHalf.isRecycled()) {
            throw new IllegalArgumentException("Cannot stitch a recycled second half");
        }
        Bitmap firstHalf = BitmapFactory.decodeByteArray(
                firstHalfJpeg, 0, firstHalfJpeg.length);
        if (firstHalf == null) {
            throw new IllegalArgumentException("Unable to decode first half JPEG");
        }
        try {
            if (firstHalf.getWidth() != layout.getHalfWidth()
                    || firstHalf.getHeight() != layout.getHalfHeight()
                    || secondHalf.getWidth() != layout.getHalfWidth()
                    || secondHalf.getHeight() != layout.getHalfHeight()) {
                throw new IllegalArgumentException("Half dimensions do not match layout");
            }
            Bitmap diptych = Bitmap.createBitmap(
                    layout.getOutputWidth(), layout.getOutputHeight(), Bitmap.Config.ARGB_8888);
            try {
                Canvas canvas = new Canvas(diptych);
                canvas.drawColor(0xFF0E0E0E);
                Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG
                        | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
                canvas.drawBitmap(firstHalf, 0f, 0f, paint);
                canvas.drawBitmap(secondHalf,
                        (float) layout.getSecondHalfLeft(),
                        (float) layout.getSecondHalfTop(), paint);
                return diptych;
            } catch (RuntimeException error) {
                if (!diptych.isRecycled()) {
                    diptych.recycle();
                }
                throw error;
            }
        } finally {
            recycleBitmap(firstHalf);
        }
    }

    public static byte[] encodeJpeg(Bitmap bitmap, int quality) {
        Objects.requireNonNull(bitmap, "bitmap");
        if (bitmap.isRecycled()) {
            throw new IllegalArgumentException("Cannot encode a recycled bitmap");
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output)) {
            throw new IllegalStateException("JPEG compression failed");
        }
        return output.toByteArray();
    }

    private Bitmap decodeJpegSubsampled(byte[] jpegBytes, ResolutionPreset preset,
                                        CameraAspectRatio aspectRatio, int rotationDegrees) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.length, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw new IllegalArgumentException("Unable to decode JPEG bounds");
        }
        FrameTransformCalculator.Transform required = FrameTransformCalculator.calculate(
                bounds.outWidth, bounds.outHeight, rotationDegrees, aspectRatio, preset, false);
        int inSampleSize = BitmapUtils.calculateInSampleSize(
                bounds.outWidth, bounds.outHeight,
                required.getRequiredSourceWidth(), required.getRequiredSourceHeight());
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
        int rawWidth = source.getWidth();
        int rawHeight = source.getHeight();
        FrameTransformCalculator.Transform transform = FrameTransformCalculator.calculate(
                rawWidth, rawHeight, rotationDegrees, aspectRatio, preset, mirrorHorizontally);
        int outW = transform.getOutputWidth();
        int outH = transform.getOutputHeight();

        // Exact full-bleed cover Matrix: center source, rotate, scale by cover factor, center output.
        Matrix matrix = new Matrix();
        matrix.postTranslate(-rawWidth * 0.5f, -rawHeight * 0.5f);
        matrix.postRotate(transform.getRotationDegrees());
        float scale = transform.getScale();
        matrix.postScale(scale, scale);
        matrix.postTranslate(outW * 0.5f, outH * 0.5f);
        if (mirrorHorizontally) {
            matrix.postScale(-1f, 1f, outW * 0.5f, outH * 0.5f);
        }

        Bitmap framed = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(framed);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        if (colorStyle != null && !colorStyle.isDoubleExposure()) {
            paint.setColorFilter(baseColorFilter(colorStyle));
        }
        canvas.drawBitmap(source, matrix, paint);
        return framed;
    }

    private Bitmap frameBitmapToDimensions(Bitmap source, int rotationDegrees,
                                           boolean mirrorHorizontally, int outW, int outH,
                                           FilmStyle colorStyle) {
        int rawWidth = source.getWidth();
        int rawHeight = source.getHeight();
        int rotation = ((rotationDegrees % 360) + 360) % 360;
        boolean swapsAxes = rotation == 90 || rotation == 270;
        int rotatedWidth = swapsAxes ? rawHeight : rawWidth;
        int rotatedHeight = swapsAxes ? rawWidth : rawHeight;
        CropMath.CropRect crop = HalfFrameLayout.centerCrop(
                rotatedWidth, rotatedHeight, outW, outH);
        float scale = Math.max((float) outW / crop.getWidth(),
                (float) outH / crop.getHeight());

        Matrix matrix = new Matrix();
        matrix.postTranslate(-rawWidth * 0.5f, -rawHeight * 0.5f);
        matrix.postRotate(rotation);
        matrix.postScale(scale, scale);
        matrix.postTranslate(outW * 0.5f, outH * 0.5f);
        if (mirrorHorizontally) {
            matrix.postScale(-1f, 1f, outW * 0.5f, outH * 0.5f);
        }

        Bitmap framed = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(framed);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG
                | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        if (colorStyle != null && !colorStyle.isDoubleExposure()) {
            paint.setColorFilter(baseColorFilter(colorStyle));
        }
        canvas.drawBitmap(source, matrix, paint);
        return framed;
    }

    private static ColorMatrixColorFilter baseColorFilter(FilmStyle style) {
        return new ColorMatrixColorFilter(new ColorMatrix(FilmColorGrade.captureMatrix(style)));
    }

    private Bitmap applyOptics(Bitmap framed, FilmStyle style, long captureTimeMillis) {
        return applyOptics(framed, style, captureTimeMillis, true);
    }

    private Bitmap applyOptics(Bitmap framed, FilmStyle style, long captureTimeMillis,
                               boolean stampEnabled) {
        switch (style) {
            case EXP_98:
                // Bold expired 90s film with the transferred quartz LED data back.
                applyVignette(framed, 0.26f, 0.32f);
                applyGrain(framed, 0.046f, false);
                applyHighlightBloom(framed, HighlightBloomStyle.EXPIRED_MAGENTA);
                if (stampEnabled) {
                    RetroStampRenderer.draw(framed, FilmStyle.EXP_98, captureTimeMillis);
                }
                return framed;
            case HELIOS_44:
                // Soviet golden-hour glass: soft peripheral roll-off over grain, warm veiling
                // flare and honey bloom, with lifted warm shadows and a restrained vignette.
                applyHeliosEdgeSoftness(framed);
                applyHighlightBloom(framed, HighlightBloomStyle.HELIOS_GOLDEN);
                applyHeliosVeilingFlare(framed);
                applyVignette(framed, 0.24f, 0.34f);
                applyGrain(framed, 0.028f, false);
                return framed;
            case POLAROID_SX70:
                // Soft faded mint-cream instant film, medium grain and soft vignette.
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
                if (stampEnabled) {
                    RetroStampRenderer.draw(framed, FilmStyle.CCD_2005, captureTimeMillis);
                }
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
     * HELIOS 44 peripheral softness: a tiny capped copy is masked to a transparent center and
     * soft edges, then screened only into the outer optical roll-off. Center detail stays sharp.
     * Working bitmap is always <= 220px on each side and recycled immediately.
     */
    private void applyHeliosEdgeSoftness(Bitmap output) {
        int width = output.getWidth();
        int height = output.getHeight();
        int[] workSize = HeliosOptics.softnessWorkingSize(width, height);
        int workWidth = workSize[0];
        int workHeight = workSize[1];
        Bitmap soft = Bitmap.createScaledBitmap(output, workWidth, workHeight, true);
        if (soft == null) {
            return;
        }
        try {
            if (!soft.isMutable()) {
                Bitmap mutable = soft.copy(Bitmap.Config.ARGB_8888, true);
                if (mutable == null) {
                    return;
                }
                recycleBitmap(soft);
                soft = mutable;
            }
            float centerX = workWidth * 0.5f;
            float centerY = workHeight * 0.5f;
            float radius = (float) Math.hypot(centerX, centerY);
            RadialGradient mask = new RadialGradient(
                    centerX, centerY, radius,
                    new int[]{0x00000000, 0x00000000, 0x55FFFFFF, 0x99FFFFFF},
                    new float[]{0f, 0.42f, 0.75f, 1f},
                    Shader.TileMode.CLAMP);
            Paint maskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            maskPaint.setShader(mask);
            maskPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
            new Canvas(soft).drawRect(0f, 0f, workWidth, workHeight, maskPaint);

            Paint composite = new Paint(Paint.ANTI_ALIAS_FLAG
                    | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
            new Canvas(output).drawBitmap(
                    soft, null, new Rect(0, 0, width, height), composite);
        } finally {
            recycleBitmap(soft);
        }
    }

    /**
     * Subtle deterministic golden veiling flare from one of four corners using SCREEN blending.
     */
    private void applyHeliosVeilingFlare(Bitmap output) {
        int width = output.getWidth();
        int height = output.getHeight();
        int corner = random.nextInt(4);
        float edgeX = (corner & 1) == 0 ? 0f : width;
        float edgeY = (corner & 2) == 0 ? 0f : height;
        float radius = Math.max(width, height) * 0.75f;
        RadialGradient gradient = new RadialGradient(
                edgeX, edgeY, radius,
                new int[]{0x34FFB866, 0x16FF9A3C, 0x00FF9A3C},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP);
        Paint flarePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        flarePaint.setShader(gradient);
        flarePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SCREEN));
        new Canvas(output).drawRect(0f, 0f, width, height, flarePaint);
    }

    /**
     * Fast pure-CPU optical bloom / halation. Both working bitmaps are capped at fixed dimensions
     * (140px for the highlight pass, 56px for the wide blur) regardless of 480P/720P/1080P, then
     * scaled directly onto the output with SCREEN blending. All intermediates are recycled.
     */
    private void applyHighlightBloom(Bitmap output, HighlightBloomStyle style) {
        if (style == null || style.getMode() == HighlightBloomStyle.Mode.NONE
                || style.getAlpha() <= 0f) {
            return;
        }
        int width = output.getWidth();
        int height = output.getHeight();
        Bitmap small = null;
        Bitmap wideSmall = null;
        try {
            int[] smallSize = fitWithinMaxDimension(width, height, BLOOM_PASS1_MAX_DIMENSION);
            int smallWidth = smallSize[0];
            int smallHeight = smallSize[1];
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
            if (mode == HighlightBloomStyle.Mode.WIDE
                    || mode == HighlightBloomStyle.Mode.DUAL_LAYER) {
                int[] wideSize = fitWithinMaxDimension(
                        width, height, BLOOM_PASS2_MAX_DIMENSION);
                int wideWidth = wideSize[0];
                int wideHeight = wideSize[1];
                wideSmall = Bitmap.createBitmap(
                        wideWidth, wideHeight, Bitmap.Config.ARGB_8888);
                new Canvas(wideSmall).drawBitmap(
                        small, null, new Rect(0, 0, wideWidth, wideHeight), filter);
            }
            if (mode == HighlightBloomStyle.Mode.DUAL_LAYER) {
                Paint add = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                add.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
                // Merge the wide layer into the capped pass-1 bitmap before the final SCREEN.
                new Canvas(small).drawBitmap(
                        wideSmall, null, new Rect(0, 0, smallWidth, smallHeight), add);
                drawBloomScaled(output, small, style.getAlpha(), filter);
            } else if (mode == HighlightBloomStyle.Mode.WIDE) {
                drawBloomScaled(output, wideSmall, style.getAlpha(), filter);
            } else {
                drawBloomScaled(output, small, style.getAlpha(), filter);
            }
        } finally {
            recycleBitmap(wideSmall);
            recycleBitmap(small);
        }
    }

    /**
     * Fits a bitmap inside a square of {@code maxDimension} on its longest side while preserving
     * aspect ratio. Never upscales the cap: returned dimensions are at most maxDimension.
     */
    static int[] fitWithinMaxDimension(int width, int height, int maxDimension) {
        if (width <= 0 || height <= 0 || maxDimension <= 0) {
            throw new IllegalArgumentException("Dimensions and cap must be positive");
        }
        int longest = Math.max(width, height);
        if (longest <= maxDimension) {
            return new int[]{width, height};
        }
        float ratio = (float) maxDimension / longest;
        int fittedWidth = Math.max(1, Math.round(width * ratio));
        int fittedHeight = Math.max(1, Math.round(height * ratio));
        return new int[]{Math.min(maxDimension, fittedWidth), Math.min(maxDimension, fittedHeight)};
    }

    private static void drawBloomScaled(Bitmap output, Bitmap glow, float alpha, Paint filter) {
        if (glow == null) {
            return;
        }
        Paint blend = new Paint(filter);
        blend.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SCREEN));
        blend.setAlpha(Math.round(clamp01(alpha) * 255f));
        new Canvas(output).drawBitmap(glow, null,
                new Rect(0, 0, output.getWidth(), output.getHeight()), blend);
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
        Bitmap output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(output);
            float gain = DOUBLE_EXPOSURE_GAIN;
            ColorMatrix gainMatrix = new ColorMatrix(new float[]{
                    gain, 0f, 0f, 0f, 0f,
                    0f, gain, 0f, 0f, 0f,
                    0f, 0f, gain, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
            });
            ColorMatrixColorFilter underexpose = new ColorMatrixColorFilter(gainMatrix);
            Paint firstPaint = new Paint(
                    Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
            firstPaint.setColorFilter(underexpose);
            canvas.drawBitmap(firstRaw, 0f, 0f, firstPaint);

            Paint secondPaint = new Paint(firstPaint);
            secondPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SCREEN));
            // Both registered exposures are underexposed by 0.68 before SCREEN so static
            // highlights retain color headroom instead of clipping to flat white.
            canvas.drawBitmap(secondRaw, 0f, 0f, secondPaint);

            applyHolgaGradeInPlace(output);
            applyGrain(output, 0.050f, false);
            drawHolgaEdgeLeak(canvas, width, height);
            return output;
        } catch (RuntimeException error) {
            if (!output.isRecycled()) {
                output.recycle();
            }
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
