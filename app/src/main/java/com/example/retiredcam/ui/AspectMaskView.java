package com.example.retiredcam.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;

import com.example.retiredcam.logic.CameraAspectRatio;

/**
 * Flat matte framing mask over the 3:4 preview. Side bars preview 3:2 portrait crops;
 * top/bottom bars preview 1:1; 4:3 and ½ use the full frame. Transitions run in 110ms without
 * rebinding CameraX.
 */
public class AspectMaskView extends View {
    private static final long TRANSITION_MS = 110L;
    private static final int MASK_COLOR = 0xFF0E0E0E;
    private static final int BORDER_COLOR = 0xFF2C2C32;

    private final Paint maskPaint = new Paint();
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float borderWidth;

    private float holeLeft;
    private float holeTop = 1f;
    private float holeRight = 1f;
    private float holeBottom = 1f;
    private boolean hasAspect;
    private boolean targetFullFrame;
    private ValueAnimator animator;

    public AspectMaskView(Context context) {
        this(context, null);
    }

    public AspectMaskView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public AspectMaskView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        float density = context.getResources().getDisplayMetrics().density;
        borderWidth = Math.max(1f, density);
        maskPaint.setStyle(Paint.Style.FILL);
        maskPaint.setColor(MASK_COLOR);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(borderWidth);
        borderPaint.setColor(BORDER_COLOR);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void setAspectRatio(CameraAspectRatio ratio) {
        if (ratio == null) {
            return;
        }
        float targetLeft;
        float targetTop;
        float targetRight;
        float targetBottom;
        switch (ratio) {
            case RATIO_3_2:
                targetLeft = 1f / 18f;
                targetTop = 0f;
                targetRight = 17f / 18f;
                targetBottom = 1f;
                break;
            case RATIO_1_1:
                targetLeft = 0f;
                targetTop = 0.125f;
                targetRight = 1f;
                targetBottom = 0.875f;
                break;
            case RATIO_4_3:
            case HALF_FRAME:
            default:
                targetLeft = 0f;
                targetTop = 0f;
                targetRight = 1f;
                targetBottom = 1f;
                break;
        }
        targetFullFrame = ratio == CameraAspectRatio.RATIO_4_3
                || ratio == CameraAspectRatio.HALF_FRAME;
        if (animator != null) {
            ValueAnimator previous = animator;
            animator = null;
            previous.cancel();
        }
        if (!hasAspect) {
            hasAspect = true;
            setHole(targetLeft, targetTop, targetRight, targetBottom);
            setVisibility(targetFullFrame ? GONE : VISIBLE);
            return;
        }
        if (holeLeft == targetLeft && holeTop == targetTop
                && holeRight == targetRight && holeBottom == targetBottom) {
            setVisibility(targetFullFrame ? GONE : VISIBLE);
            return;
        }
        final float startLeft = holeLeft;
        final float startTop = holeTop;
        final float startRight = holeRight;
        final float startBottom = holeBottom;
        final float endLeft = targetLeft;
        final float endTop = targetTop;
        final float endRight = targetRight;
        final float endBottom = targetBottom;
        final ValueAnimator transition = ValueAnimator.ofFloat(0f, 1f);
        animator = transition;
        transition.setDuration(TRANSITION_MS);
        transition.setInterpolator(new AccelerateDecelerateInterpolator());
        transition.addUpdateListener(animation -> {
            float fraction = (float) animation.getAnimatedValue();
            setHole(
                    startLeft + (endLeft - startLeft) * fraction,
                    startTop + (endTop - startTop) * fraction,
                    startRight + (endRight - startRight) * fraction,
                    startBottom + (endBottom - startBottom) * fraction);
        });
        transition.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (animator == transition) {
                    animator = null;
                    if (targetFullFrame) {
                        setVisibility(GONE);
                    }
                }
            }
        });
        setVisibility(VISIBLE);
        transition.start();
    }

    private void setHole(float left, float top, float right, float bottom) {
        holeLeft = left;
        holeTop = top;
        holeRight = right;
        holeBottom = bottom;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        float left = holeLeft * width;
        float top = holeTop * height;
        float right = holeRight * width;
        float bottom = holeBottom * height;

        if (left > 0f) {
            canvas.drawRect(0f, 0f, left, height, maskPaint);
        }
        if (right < width) {
            canvas.drawRect(right, 0f, width, height, maskPaint);
        }
        if (top > 0f) {
            canvas.drawRect(left, 0f, right, top, maskPaint);
        }
        if (bottom < height) {
            canvas.drawRect(left, bottom, right, height, maskPaint);
        }

        float inset = borderWidth * 0.5f;
        if (right - left > borderWidth && bottom - top > borderWidth) {
            canvas.drawRect(
                    left + inset, top + inset, right - inset, bottom - inset, borderPaint);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            ValueAnimator previous = animator;
            animator = null;
            previous.cancel();
        }
        super.onDetachedFromWindow();
    }
}
