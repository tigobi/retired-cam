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

import com.example.retiredcam.R;
import com.example.retiredcam.logic.ContactSheetLayout;
import com.example.retiredcam.logic.ResolutionPreset;
import com.example.retiredcam.ui.StyleResources;

import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Renders a matte-black 35mm contact sheet (4-6 frames) with sprocket holes, header/date,
 * orange frame numbers and EXIF style labels, then saves it to the Retired Camera album.
 */
public final class ContactSheetGenerator {
    private static final int SOURCE_MAX_PX = 1200;
    private static final int COLOR_SHEET_BG = 0xFF0C0C0C;
    private static final int COLOR_FILM_RAIL = 0xFF151515;
    private static final int COLOR_PAPER = 0xFFF2F2F2;
    private static final int COLOR_LABEL = 0xFFC8C8C8;
    private static final int COLOR_ACCENT = 0xFFFF6B00;

    private ContactSheetGenerator() {
    }

    public static Uri generate(Context context, List<GalleryPhoto> photos) throws IOException {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(photos, "photos");
        final List<GalleryPhoto> chosen = new ArrayList<>(photos);
        final ContactSheetLayout layout = new ContactSheetLayout(chosen.size());
        final Context localizedContext = context;
        final Context appContext = context.getApplicationContext();
        final ContentResolver resolver = appContext.getContentResolver();
        ResolutionPreset preset = ResolutionPreset.fromStoredName(
                context.getSharedPreferences(ResolutionPreset.PREFS_NAME, Context.MODE_PRIVATE)
                        .getString(ResolutionPreset.PREF_KEY, null));
        String header = context.getString(R.string.contact_sheet_header_format, preset.getLabel());

        Bitmap sheet = null;
        try {
            sheet = Bitmap.createBitmap(
                    layout.getSheetWidth(), layout.getSheetHeight(), Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(sheet);
            drawContactSheet(canvas, layout, chosen, resolver, localizedContext, header);
            return MediaStoreSaver.saveTagged(
                    appContext, sheet, MediaStoreSaver.CONTACT_SHEET_STYLE_TAG);
        } finally {
            if (sheet != null && !sheet.isRecycled()) {
                sheet.recycle();
            }
        }
    }

    private static void drawContactSheet(Canvas canvas, ContactSheetLayout layout,
                                         List<GalleryPhoto> photos, ContentResolver resolver,
                                         Context context, String header) {
        canvas.drawColor(COLOR_SHEET_BG);
        drawFilmRailsAndPerforations(canvas, layout);
        drawHeader(canvas, layout, header);
        drawFrames(canvas, layout, photos, resolver, context);
    }

    private static void drawFilmRailsAndPerforations(Canvas canvas, ContactSheetLayout layout) {
        int width = layout.getSheetWidth();
        int height = layout.getSheetHeight();
        Paint railPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        railPaint.setColor(COLOR_FILM_RAIL);
        canvas.drawRect(0f, 0f, width, 98f, railPaint);
        canvas.drawRect(0f, height - 98f, width, height, railPaint);

        Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        shadowPaint.setColor(0xAA000000);
        Paint holePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        holePaint.setColor(0xFFE9E4D6);
        Paint holeOutline = new Paint(Paint.ANTI_ALIAS_FLAG);
        holeOutline.setStyle(Paint.Style.STROKE);
        holeOutline.setStrokeWidth(2.5f);
        holeOutline.setColor(0xFF343434);

        float radius = 11f;
        for (ContactSheetLayout.Rect hole : layout.getSprocketHoles()) {
            RectF rect = new RectF(hole.getLeft(), hole.getTop(), hole.getRight(), hole.getBottom());
            RectF shadow = new RectF(rect.left + 3f, rect.top + 4f, rect.right + 3f, rect.bottom + 4f);
            canvas.drawRoundRect(shadow, radius, radius, shadowPaint);
            canvas.drawRoundRect(rect, radius, radius, holePaint);
            canvas.drawRoundRect(rect, radius, radius, holeOutline);
        }
    }

    private static void drawHeader(Canvas canvas, ContactSheetLayout layout, String header) {
        Paint headerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        headerPaint.setColor(COLOR_PAPER);
        headerPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        headerPaint.setTextSize(42f);
        canvas.drawText(header, layout.getHeaderLeft(), layout.getHeaderBaselineY(), headerPaint);

        Paint datePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        datePaint.setColor(COLOR_LABEL);
        datePaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL));
        datePaint.setTextSize(34f);
        datePaint.setTextAlign(Paint.Align.RIGHT);
        String date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        canvas.drawText(date, layout.getHeaderRight(), layout.getHeaderBaselineY(), datePaint);

        Paint rulePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        rulePaint.setColor(COLOR_ACCENT);
        rulePaint.setStrokeWidth(3f);
        canvas.drawLine(layout.getHeaderLeft(), layout.getHeaderRuleY(),
                layout.getHeaderRight(), layout.getHeaderRuleY(), rulePaint);
    }

    private static void drawFrames(Canvas canvas, ContactSheetLayout layout,
                                   List<GalleryPhoto> photos, ContentResolver resolver,
                                   Context context) {
        Paint imagePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        Paint windowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        windowPaint.setColor(0xFF070707);
        Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(2f);
        borderPaint.setColor(0xFF303030);

        Paint numberPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        numberPaint.setColor(COLOR_ACCENT);
        numberPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        numberPaint.setTextSize(34f);

        Paint stylePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        stylePaint.setColor(COLOR_LABEL);
        stylePaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL));
        stylePaint.setTextSize(24f);

        List<ContactSheetLayout.FrameSlot> slots = layout.getFrameSlots();
        for (int i = 0; i < slots.size(); i++) {
            ContactSheetLayout.FrameSlot slot = slots.get(i);
            GalleryPhoto photo = photos.get(i);
            ContactSheetLayout.Rect target = slot.getImageRect();
            RectF targetRect = new RectF(target.getLeft(), target.getTop(), target.getRight(), target.getBottom());
            canvas.drawRect(targetRect, windowPaint);

            Bitmap source = null;
            try {
                source = decodeSource(resolver, photo.getUri());
                if (source != null) {
                    float scale = Math.min(
                            target.getWidth() / (float) source.getWidth(),
                            target.getHeight() / (float) source.getHeight());
                    float drawWidth = source.getWidth() * scale;
                    float drawHeight = source.getHeight() * scale;
                    float left = target.getLeft() + (target.getWidth() - drawWidth) * 0.5f;
                    float top = target.getTop() + (target.getHeight() - drawHeight) * 0.5f;
                    RectF destination = new RectF(left, top, left + drawWidth, top + drawHeight);
                    canvas.drawBitmap(source, null, destination, imagePaint);
                }
            } finally {
                if (source != null && !source.isRecycled()) {
                    source.recycle();
                }
            }

            canvas.drawRect(targetRect, borderPaint);
            canvas.drawText(slot.getFrameLabel(), slot.getNumberX(), slot.getNumberBaselineY(), numberPaint);
            String styleTag = PhotoExif.read(resolver, photo.getUri(), photo.getDateMillis()).getStyleTag();
            String styleLabel = StyleResources.labelForTag(context, styleTag);
            canvas.drawText(styleLabel, slot.getStyleX(), slot.getStyleBaselineY(), stylePaint);
        }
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
