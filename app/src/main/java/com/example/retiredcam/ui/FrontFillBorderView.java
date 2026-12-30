package com.example.retiredcam.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

/**
 * Flat luminous framing border for front-camera screen flash. Draws a single even-odd path
 * around the viewfinder perimeter, leaving a clear rounded central window for framing the face.
 */
public class FrontFillBorderView extends View {
    private static final int DEFAULT_FLASH_TINT = 0xFFF2E0;
    private static final int BORDER_ALPHA = 0xEB;
    private static final float INSET_DP = 34f;
    private static final float CORNER_RADIUS_DP = 16f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path borderPath = new Path();
    private final float insetPx;
    private final float cornerRadiusPx;

    public FrontFillBorderView(Context context) {
        this(context, null);
    }

    public FrontFillBorderView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public FrontFillBorderView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        float density = context.getResources().getDisplayMetrics().density;
        insetPx = INSET_DP * density;
        cornerRadiusPx = CORNER_RADIUS_DP * density;
        paint.setStyle(Paint.Style.FILL);
        setFlashTintColor(DEFAULT_FLASH_TINT);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void setFlashTintColor(int tintRgb) {
        paint.setColor((BORDER_ALPHA << 24) | (tintRgb & 0x00FFFFFF));
        invalidate();
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        borderPath.reset();
        float right = width - insetPx;
        float bottom = height - insetPx;
        if (insetPx <= 0f || right <= insetPx || bottom <= insetPx) {
            return;
        }
        borderPath.setFillType(Path.FillType.EVEN_ODD);
        borderPath.addRect(0f, 0f, width, height, Path.Direction.CW);
        borderPath.addRoundRect(
                insetPx, insetPx, right, bottom,
                cornerRadiusPx, cornerRadiusPx,
                Path.Direction.CW);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (borderPath.isEmpty()) {
            return;
        }
        canvas.drawPath(borderPath, paint);
    }
}
