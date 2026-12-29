package com.example.retiredcam.ui;

import android.animation.AnimatorSet;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;

/**
 * Transparent touch layer over the viewfinder. Taps call the focus listener and show an animated
 * orange corner-bracket reticle at the tapped viewfinder coordinates.
 */
public class FocusReticleView extends View {

    public interface OnFocusTapListener {
        void onFocusTap(float x, float y);
    }

    private static final int ACCENT_COLOR = 0xFFFF6B00;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float halfSize;
    private final float armLength;
    private final int touchSlop;

    private OnFocusTapListener listener;
    private AnimatorSet reticleAnimator;
    private float touchDownX;
    private float touchDownY;
    private boolean tapCandidate;
    private float centerX;
    private float centerY;
    private float scaleFactor = 1f;
    private float reticleAlpha;

    public FocusReticleView(Context context) {
        this(context, null);
    }

    public FocusReticleView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public FocusReticleView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        float density = context.getResources().getDisplayMetrics().density;
        halfSize = 33f * density;
        armLength = 12f * density;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        paint.setColor(ACCENT_COLOR);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f * density);
        paint.setStrokeCap(Paint.Cap.SQUARE);
        paint.setStrokeJoin(Paint.Join.MITER);
    }

    public void setOnFocusTapListener(OnFocusTapListener listener) {
        this.listener = listener;
    }

    public void showAt(float x, float y) {
        cancelReticleAnimator();
        float initialScale = 1.28f;
        float clampPadding = halfSize * initialScale + 2f;
        if (getWidth() > 0 && getHeight() > 0) {
            centerX = Math.max(clampPadding, Math.min(getWidth() - clampPadding, x));
            centerY = Math.max(clampPadding, Math.min(getHeight() - clampPadding, y));
        } else {
            centerX = x;
            centerY = y;
        }
        scaleFactor = initialScale;
        reticleAlpha = 1f;
        invalidate();

        ValueAnimator settle = ValueAnimator.ofFloat(0f, 1f);
        settle.setDuration(180L);
        settle.setInterpolator(new DecelerateInterpolator());
        settle.addUpdateListener(animation -> {
            float fraction = (float) animation.getAnimatedValue();
            scaleFactor = initialScale + (1f - initialScale) * fraction;
            reticleAlpha = 1f;
            invalidate();
        });

        ValueAnimator fade = ValueAnimator.ofFloat(1f, 0f);
        fade.setDuration(320L);
        fade.setStartDelay(900L);
        fade.addUpdateListener(animation -> {
            reticleAlpha = (float) animation.getAnimatedValue();
            invalidate();
        });

        reticleAnimator = new AnimatorSet();
        reticleAnimator.playSequentially(settle, fade);
        reticleAnimator.start();
    }

    public void clear() {
        cancelReticleAnimator();
        reticleAlpha = 0f;
        invalidate();
    }

    private void cancelReticleAnimator() {
        if (reticleAnimator != null) {
            reticleAnimator.cancel();
            reticleAnimator = null;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                touchDownX = event.getX();
                touchDownY = event.getY();
                tapCandidate = true;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (tapCandidate) {
                    float dx = event.getX() - touchDownX;
                    float dy = event.getY() - touchDownY;
                    if (dx * dx + dy * dy > touchSlop * touchSlop) {
                        tapCandidate = false;
                    }
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (tapCandidate) {
                    performClick();
                    if (listener != null) {
                        listener.onFocusTap(event.getX(), event.getY());
                    }
                }
                tapCandidate = false;
                return true;
            case MotionEvent.ACTION_CANCEL:
                tapCandidate = false;
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (reticleAlpha <= 0f || scaleFactor <= 0f) {
            return;
        }
        paint.setAlpha(Math.round(255f * Math.max(0f, Math.min(1f, reticleAlpha))));
        float half = halfSize * scaleFactor;
        float arm = armLength * scaleFactor;
        float left = centerX - half;
        float right = centerX + half;
        float top = centerY - half;
        float bottom = centerY + half;

        // Top-left
        canvas.drawLine(left, top + arm, left, top, paint);
        canvas.drawLine(left, top, left + arm, top, paint);
        // Top-right
        canvas.drawLine(right - arm, top, right, top, paint);
        canvas.drawLine(right, top, right, top + arm, paint);
        // Bottom-right
        canvas.drawLine(right, bottom - arm, right, bottom, paint);
        canvas.drawLine(right, bottom, right - arm, bottom, paint);
        // Bottom-left
        canvas.drawLine(left + arm, bottom, left, bottom, paint);
        canvas.drawLine(left, bottom, left, bottom - arm, paint);
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelReticleAnimator();
        super.onDetachedFromWindow();
    }
}
