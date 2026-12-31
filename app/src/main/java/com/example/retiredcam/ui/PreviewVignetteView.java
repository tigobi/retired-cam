package com.example.retiredcam.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

/**
 * Radial lens vignette pre-rendered once into a small cached bitmap and stretched behind LIVE preview.
 */
public class PreviewVignetteView extends View {
    private static final int GRADIENT_SIZE = 128;
    private static final int[] GRADIENT_COLORS = {
            0x00000000, 0x08000000, 0x8C000000, 0xD9000000
    };
    private static final float[] GRADIENT_STOPS = {0f, 0.42f, 0.78f, 1f};

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Rect destination = new Rect();
    private Bitmap vignetteBitmap;

    public PreviewVignetteView(Context context) {
        super(context);
        ensureVignetteBitmap();
    }

    public PreviewVignetteView(Context context, AttributeSet attrs) {
        super(context, attrs);
        ensureVignetteBitmap();
    }

    public PreviewVignetteView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        ensureVignetteBitmap();
    }

    private void ensureVignetteBitmap() {
        if (vignetteBitmap != null && !vignetteBitmap.isRecycled()) {
            return;
        }
        Bitmap bitmap = Bitmap.createBitmap(
                GRADIENT_SIZE, GRADIENT_SIZE, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        float center = GRADIENT_SIZE * 0.5f;
        float radius = (float) Math.sqrt(center * center + center * center) * 0.94f;
        Paint gradientPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        gradientPaint.setShader(new RadialGradient(
                center, center, radius,
                GRADIENT_COLORS, GRADIENT_STOPS, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, GRADIENT_SIZE, GRADIENT_SIZE, gradientPaint);
        vignetteBitmap = bitmap;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        ensureVignetteBitmap();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (vignetteBitmap != null) {
            vignetteBitmap.recycle();
            vignetteBitmap = null;
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        Bitmap bitmap = vignetteBitmap;
        if (bitmap == null || bitmap.isRecycled()) {
            return;
        }
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        destination.set(0, 0, width, height);
        canvas.drawBitmap(bitmap, null, destination, paint);
    }
}
