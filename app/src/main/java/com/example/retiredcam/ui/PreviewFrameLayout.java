package com.example.retiredcam.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.FrameLayout;

/**
 * Fills the space offered by ConstraintLayout but lays every child out in the largest centered
 * 3:4 rectangle that fits. This keeps the camera stream, reticle, reveal badge, flash overlay and
 * permission panel aligned on both 16:9 and 20:9 portrait screens without overlap.
 */
public class PreviewFrameLayout extends FrameLayout {
    private static final int RATIO_WIDTH = 3;
    private static final int RATIO_HEIGHT = 4;

    private int previewWidth;
    private int previewHeight;

    public PreviewFrameLayout(Context context) {
        super(context);
    }

    public PreviewFrameLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public PreviewFrameLayout(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int availableWidth = MeasureSpec.getSize(widthMeasureSpec);
        int availableHeight = MeasureSpec.getSize(heightMeasureSpec);
        if (availableWidth <= 0 || availableHeight <= 0) {
            previewWidth = 0;
            previewHeight = 0;
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            return;
        }

        if ((long) availableWidth * RATIO_HEIGHT <= (long) availableHeight * RATIO_WIDTH) {
            // 3:4 target; width-limited branch keeps the largest exact integer ratio that fits.
            // Width-limited: full available width, derive height from 3:4.
            previewWidth = availableWidth;
            previewHeight = (int) ((long) previewWidth * RATIO_HEIGHT / RATIO_WIDTH);
        } else {
            // Height-limited: full available height, derive width from 3:4.
            previewHeight = availableHeight;
            previewWidth = (int) ((long) previewHeight * RATIO_WIDTH / RATIO_HEIGHT);
        }
        previewWidth = Math.max(1, previewWidth);
        previewHeight = Math.max(1, previewHeight);

        int childWidthSpec = MeasureSpec.makeMeasureSpec(previewWidth, MeasureSpec.EXACTLY);
        int childHeightSpec = MeasureSpec.makeMeasureSpec(previewHeight, MeasureSpec.EXACTLY);
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() != GONE) {
                child.measure(childWidthSpec, childHeightSpec);
            }
        }
        setMeasuredDimension(
                resolveSize(availableWidth, widthMeasureSpec),
                resolveSize(availableHeight, heightMeasureSpec));
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int width = right - left;
        int height = bottom - top;
        int childLeft = Math.max(0, (width - previewWidth) / 2);
        int childTop = Math.max(0, (height - previewHeight) / 2);
        int childRight = Math.min(width, childLeft + previewWidth);
        int childBottom = Math.min(height, childTop + previewHeight);
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() != GONE) {
                child.layout(childLeft, childTop, childRight, childBottom);
            }
        }
    }
}
