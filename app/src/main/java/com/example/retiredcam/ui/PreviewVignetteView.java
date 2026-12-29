package com.example.retiredcam.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

/**
 * Allocation-free radial lens vignette used only while LIVE preview filtering is enabled.
 */
public class PreviewVignetteView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float width;
    private float height;

    public PreviewVignetteView(Context context) {
        super(context);
    }

    public PreviewVignetteView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public PreviewVignetteView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        width = w;
        height = h;
        if (w <= 0 || h <= 0) {
            return;
        }
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float radius = (float) Math.sqrt(cx * cx + cy * cy) * 0.94f;
        paint.setShader(new RadialGradient(
                cx, cy, radius,
                new int[]{0x00000000, 0x08000000, 0x8C000000, 0xD9000000},
                new float[]{0f, 0.42f, 0.78f, 1f},
                Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (width <= 0f || height <= 0f) {
            return;
        }
        canvas.drawRect(0f, 0f, width, height, paint);
    }
}
