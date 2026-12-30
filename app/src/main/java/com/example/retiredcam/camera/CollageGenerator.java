package com.example.retiredcam.camera;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.Uri;

import com.example.retiredcam.logic.CollageLayout;
import com.example.retiredcam.logic.CollageTheme;
import com.example.retiredcam.logic.FilmStyle;

import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Renders a clean editorial 2-column collage (4-6 photos) in DARK or PAPER theme with
 * aspect-preserving centerInside photos, thin image hairlines, numbered camera captions and a
 * minimal footer, then saves it to the Retired Camera album.
 */
public final class CollageGenerator {
    private static final int SOURCE_MAX_PX = 1200;
    private static final float IMAGE_BORDER_WIDTH = 1.5f;
    private static final float FOOTER_DIVIDER_WIDTH = 1f;
    private static final float NUMBER_TEXT_SIZE = 28f;
    private static final float CAMERA_TEXT_SIZE = 26f;
    private static final float FOOTER_TEXT_SIZE = 24f;
    private static final float CAPTION_GAP = 28f;

    private CollageGenerator() {
    }

    public static Uri generate(Context context, List<GalleryPhoto> photos) throws IOException {
        return generate(context, photos, CollageTheme.DARK);
    }

    public static Uri generate(Context context, List<GalleryPhoto> photos, CollageTheme theme)
            throws IOException {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(photos, "photos");
        final List<GalleryPhoto> chosen = new ArrayList<>(photos);
        final CollageLayout layout = new CollageLayout(chosen.size());
        final CollageTheme resolvedTheme = theme == null ? CollageTheme.DARK : theme;
        final Context appContext = context.getApplicationContext();
        final ContentResolver resolver = appContext.getContentResolver();

        Bitmap collage = null;
        try {
            collage = Bitmap.createBitmap(
                    layout.getSheetWidth(), layout.getSheetHeight(), Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(collage);
            drawCollage(canvas, layout, chosen, resolver, resolvedTheme);
            return MediaStoreSaver.saveCollage(
                    appContext, collage, System.currentTimeMillis());
        } finally {
            if (collage != null && !collage.isRecycled()) {
                collage.recycle();
            }
        }
    }

    private static void drawCollage(Canvas canvas, CollageLayout layout,
                                    List<GalleryPhoto> photos, ContentResolver resolver,
                                    CollageTheme theme) {
        canvas.drawColor(theme.getCanvasBackground());

        Paint backdropPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        backdropPaint.setStyle(Paint.Style.FILL);
        backdropPaint.setColor(theme.getCellBackdrop());

        Paint imagePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(IMAGE_BORDER_WIDTH);
        borderPaint.setColor(theme.getImageBorder());

        Paint numberPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        numberPaint.setColor(theme.getPrimaryCaption());
        numberPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        numberPaint.setTextSize(NUMBER_TEXT_SIZE);

        Paint cameraPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        cameraPaint.setColor(theme.getSecondaryCaption());
        cameraPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL));
        cameraPaint.setTextSize(CAMERA_TEXT_SIZE);

        List<CollageLayout.FrameSlot> slots = layout.getFrameSlots();
        for (int i = 0; i < slots.size(); i++) {
            CollageLayout.FrameSlot slot = slots.get(i);
            GalleryPhoto photo = photos.get(i);
            CollageLayout.Rect slotRect = slot.getSlotRect();
            canvas.drawRect(toRectF(slotRect), backdropPaint);

            CollageLayout.Rect drawnRect = slotRect;
            Bitmap source = null;
            try {
                source = decodeSource(resolver, photo.getUri());
                if (source != null) {
                    drawnRect = CollageLayout.centerInside(
                            slotRect, source.getWidth(), source.getHeight());
                    canvas.drawBitmap(source, null, toRectF(drawnRect), imagePaint);
                }
            } finally {
                if (source != null && !source.isRecycled()) {
                    source.recycle();
                }
            }
            canvas.drawRect(toRectF(drawnRect), borderPaint);

            canvas.drawText(slot.getFrameLabel(), slot.getCaptionX(),
                    slot.getCaptionBaselineY(), numberPaint);
            PhotoExif.Metadata metadata =
                    PhotoExif.read(resolver, photo.getUri(), photo.getDateMillis());
            String cameraName = resolveCameraCaption(metadata);
            if (cameraName != null && !cameraName.isEmpty()) {
                float cameraX = slot.getCaptionX()
                        + numberPaint.measureText(slot.getFrameLabel()) + CAPTION_GAP;
                canvas.drawText(cameraName, cameraX, slot.getCaptionBaselineY(), cameraPaint);
            }
        }

        Paint dividerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dividerPaint.setColor(theme.getFooterDivider());
        dividerPaint.setStrokeWidth(FOOTER_DIVIDER_WIDTH);
        canvas.drawLine(layout.getFooterLeft(), layout.getFooterDividerY(),
                layout.getFooterRight(), layout.getFooterDividerY(), dividerPaint);

        Paint brandPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        brandPaint.setColor(theme.getPrimaryCaption());
        brandPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        brandPaint.setTextSize(FOOTER_TEXT_SIZE);
        canvas.drawText("RETIRED CAM", layout.getFooterLeft(),
                layout.getFooterBaselineY(), brandPaint);

        Paint datePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        datePaint.setColor(theme.getSecondaryCaption());
        datePaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL));
        datePaint.setTextSize(FOOTER_TEXT_SIZE);
        datePaint.setTextAlign(Paint.Align.RIGHT);
        String date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        canvas.drawText(date, layout.getFooterRight(), layout.getFooterBaselineY(), datePaint);
    }

    private static String resolveCameraCaption(PhotoExif.Metadata metadata) {
        FilmStyle mapped = FilmStyle.fromStoredName(metadata.getStyleTag());
        if (mapped != null) {
            return mapped.getHudName();
        }
        String cameraModel = metadata.getCameraModel();
        if (cameraModel == null || cameraModel.isEmpty()
                || MediaStoreSaver.EXIF_MODEL.equals(cameraModel)) {
            return null;
        }
        return cameraModel;
    }

    private static RectF toRectF(CollageLayout.Rect rect) {
        return new RectF(rect.getLeft(), rect.getTop(), rect.getRight(), rect.getBottom());
    }

    private static Bitmap decodeSource(ContentResolver resolver, Uri uri) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream input = resolver.openInputStream(uri)) {
            if (input == null) {
                return null;
            }
            BitmapFactory.decodeStream(input, null, bounds);
        } catch (IOException | RuntimeException error) {
            return null;
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null;
        }
        int largest = Math.max(bounds.outWidth, bounds.outHeight);
        int sampleSize = 1;
        while (largest / sampleSize > SOURCE_MAX_PX) {
            sampleSize *= 2;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        try (InputStream input = resolver.openInputStream(uri)) {
            if (input == null) {
                return null;
            }
            return BitmapFactory.decodeStream(input, null, options);
        } catch (IOException | RuntimeException error) {
            return null;
        }
    }
}
