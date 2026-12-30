package com.example.retiredcam.ui;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewParent;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.Objects;

/**
 * Google Photos / Telegram style slide multi-select for the gallery grid.
 *
 * <p>A long press selects the anchor photo and starts a contiguous range drag while the finger
 * stays down. Dragging toward either edge within 56dp auto-scrolls the grid and keeps extending
 * the range. Normal taps, clicks and unselected scroll gestures remain delegated to the grid.</p>
 */
public final class DragSelectTouchListener implements RecyclerView.OnItemTouchListener {

    public interface OnDragSelectListener {
        void onDragSelectionStarted(int anchorPosition);

        void onDragSelectionMoved(int currentPosition);

        void onDragSelectionFinished();
    }

    private final RecyclerView recyclerView;
    private final OnDragSelectListener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final int touchSlop;
    private final int longPressTimeout;
    private final float edgeThreshold;
    private final float maxScrollSpeed;

    private boolean tracking;
    private boolean dragSelecting;
    private boolean autoScrolling;
    private int activePointerId = MotionEvent.INVALID_POINTER_ID;
    private int anchorPosition = RecyclerView.NO_POSITION;
    private int currentPosition = RecyclerView.NO_POSITION;
    private float downX;
    private float downY;
    private float lastX;
    private float lastY;

    private final Runnable longPressRunnable = new Runnable() {
        @Override
        public void run() {
            if (!tracking || dragSelecting || anchorPosition == RecyclerView.NO_POSITION) {
                return;
            }
            dragSelecting = true;
            currentPosition = anchorPosition;
            recyclerView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            requestParentDisallowIntercept(true);
            listener.onDragSelectionStarted(anchorPosition);
        }
    };

    private final Runnable autoScrollRunnable = new Runnable() {
        @Override
        public void run() {
            if (!dragSelecting || !tracking) {
                autoScrolling = false;
                return;
            }
            int dy = computeAutoScrollDy();
            if (dy == 0) {
                autoScrolling = false;
                return;
            }
            recyclerView.scrollBy(0, dy);
            int position = findPositionAt(lastX, lastY);
            if (position != RecyclerView.NO_POSITION) {
                updateCurrentPosition(position);
            }
            recyclerView.postOnAnimation(this);
        }
    };

    public DragSelectTouchListener(Context context, RecyclerView recyclerView,
                                   OnDragSelectListener listener) {
        this.recyclerView = Objects.requireNonNull(recyclerView, "recyclerView");
        this.listener = Objects.requireNonNull(listener, "listener");
        ViewConfiguration configuration = ViewConfiguration.get(context);
        touchSlop = configuration.getScaledTouchSlop();
        longPressTimeout = ViewConfiguration.getLongPressTimeout();
        float density = context.getResources().getDisplayMetrics().density;
        edgeThreshold = 56f * density;
        maxScrollSpeed = 18f * density;
    }

    @Override
    public boolean onInterceptTouchEvent(@NonNull RecyclerView rv, @NonNull MotionEvent event) {
        if (rv != recyclerView) {
            return false;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                resetGesture();
                beginTracking(event);
                // Let the child receive DOWN so normal taps still click thumbnails.
                return false;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (!dragSelecting) {
                    cancelTracking();
                    return false;
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragSelecting) {
                    handleActiveMove(event);
                    return true;
                }
                checkPendingMovement(event);
                return false;
            case MotionEvent.ACTION_UP:
                if (dragSelecting) {
                    handleActiveUp(event);
                    return true;
                }
                cancelTracking();
                return false;
            case MotionEvent.ACTION_CANCEL:
                if (dragSelecting) {
                    finishDragSelection();
                    return true;
                }
                cancelTracking();
                return false;
            default:
                return false;
        }
    }

    @Override
    public void onTouchEvent(@NonNull RecyclerView rv, @NonNull MotionEvent event) {
        if (rv != recyclerView) {
            return;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                if (dragSelecting) {
                    handleActiveMove(event);
                }
                break;
            case MotionEvent.ACTION_UP:
                if (dragSelecting) {
                    handleActiveUp(event);
                } else {
                    cancelTracking();
                }
                break;
            case MotionEvent.ACTION_CANCEL:
                if (dragSelecting) {
                    finishDragSelection();
                } else {
                    cancelTracking();
                }
                break;
            default:
                break;
        }
    }

    @Override
    public void onRequestDisallowInterceptTouchEvent(boolean disallowIntercept) {
        // The gallery grid owns its own scroll; no extra work needed here.
    }

    /**
     * Releases pending timers and leaves the grid ready for removal from the RecyclerView.
     */
    public void release() {
        resetGesture();
    }

    private void beginTracking(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();
        int position = findDirectPositionAt(x, y);
        if (position == RecyclerView.NO_POSITION) {
            return;
        }
        tracking = true;
        activePointerId = event.getPointerId(0);
        downX = x;
        downY = y;
        lastX = x;
        lastY = y;
        anchorPosition = position;
        currentPosition = position;
        handler.postDelayed(longPressRunnable, longPressTimeout);
    }

    private void checkPendingMovement(MotionEvent event) {
        if (!tracking || activePointerId == MotionEvent.INVALID_POINTER_ID) {
            return;
        }
        int pointerIndex = event.findPointerIndex(activePointerId);
        if (pointerIndex < 0) {
            cancelTracking();
            return;
        }
        float x = event.getX(pointerIndex);
        float y = event.getY(pointerIndex);
        float dx = x - downX;
        float dy = y - downY;
        if (dx * dx + dy * dy > touchSlop * touchSlop) {
            // Normal scroll/drag: cancel the pending long press and let RecyclerView handle it.
            cancelTracking();
        }
    }

    private void handleActiveMove(MotionEvent event) {
        float x;
        float y;
        int pointerIndex = activePointerId == MotionEvent.INVALID_POINTER_ID
                ? -1 : event.findPointerIndex(activePointerId);
        if (pointerIndex >= 0) {
            x = event.getX(pointerIndex);
            y = event.getY(pointerIndex);
        } else {
            x = event.getX();
            y = event.getY();
        }
        lastX = x;
        lastY = y;
        int position = findPositionAt(lastX, lastY);
        if (position != RecyclerView.NO_POSITION) {
            updateCurrentPosition(position);
        }
        updateAutoScroll();
    }

    private void handleActiveUp(MotionEvent event) {
        float x;
        float y;
        int pointerIndex = activePointerId == MotionEvent.INVALID_POINTER_ID
                ? -1 : event.findPointerIndex(activePointerId);
        if (pointerIndex >= 0) {
            x = event.getX(pointerIndex);
            y = event.getY(pointerIndex);
        } else {
            x = event.getX();
            y = event.getY();
        }
        lastX = x;
        lastY = y;
        int position = findPositionAt(lastX, lastY);
        if (position != RecyclerView.NO_POSITION) {
            updateCurrentPosition(position);
        }
        finishDragSelection();
    }

    private void updateCurrentPosition(int position) {
        if (position == currentPosition || position == RecyclerView.NO_POSITION) {
            return;
        }
        currentPosition = position;
        listener.onDragSelectionMoved(position);
    }

    private void updateAutoScroll() {
        int dy = computeAutoScrollDy();
        if (dy == 0) {
            stopAutoScroll();
            return;
        }
        if (!autoScrolling) {
            autoScrolling = true;
            recyclerView.postOnAnimation(autoScrollRunnable);
        }
    }

    private int computeAutoScrollDy() {
        int height = recyclerView.getHeight();
        if (height <= 0) {
            return 0;
        }
        if (lastY < edgeThreshold) {
            float intensity = clamp01((edgeThreshold - lastY) / edgeThreshold);
            return -Math.max(1, Math.round(maxScrollSpeed * intensity));
        }
        float bottomEdge = height - edgeThreshold;
        if (lastY > bottomEdge) {
            float intensity = clamp01((lastY - bottomEdge) / edgeThreshold);
            return Math.max(1, Math.round(maxScrollSpeed * intensity));
        }
        return 0;
    }

    private static float clamp01(float value) {
        if (value < 0f) {
            return 0f;
        }
        if (value > 1f) {
            return 1f;
        }
        return value;
    }

    private void stopAutoScroll() {
        autoScrolling = false;
        recyclerView.removeCallbacks(autoScrollRunnable);
    }

    private void finishDragSelection() {
        boolean wasSelecting = dragSelecting;
        handler.removeCallbacks(longPressRunnable);
        stopAutoScroll();
        tracking = false;
        dragSelecting = false;
        activePointerId = MotionEvent.INVALID_POINTER_ID;
        requestParentDisallowIntercept(false);
        if (wasSelecting) {
            listener.onDragSelectionFinished();
        }
        anchorPosition = RecyclerView.NO_POSITION;
        currentPosition = RecyclerView.NO_POSITION;
    }

    private void cancelTracking() {
        handler.removeCallbacks(longPressRunnable);
        stopAutoScroll();
        tracking = false;
        dragSelecting = false;
        activePointerId = MotionEvent.INVALID_POINTER_ID;
        anchorPosition = RecyclerView.NO_POSITION;
        currentPosition = RecyclerView.NO_POSITION;
        requestParentDisallowIntercept(false);
    }

    private void resetGesture() {
        handler.removeCallbacks(longPressRunnable);
        stopAutoScroll();
        tracking = false;
        dragSelecting = false;
        activePointerId = MotionEvent.INVALID_POINTER_ID;
        anchorPosition = RecyclerView.NO_POSITION;
        currentPosition = RecyclerView.NO_POSITION;
        requestParentDisallowIntercept(false);
    }

    private void requestParentDisallowIntercept(boolean disallow) {
        ViewParent parent = recyclerView.getParent();
        if (parent != null) {
            parent.requestDisallowInterceptTouchEvent(disallow);
        }
    }

    private int findDirectPositionAt(float x, float y) {
        View child = recyclerView.findChildViewUnder(x, y);
        if (child == null) {
            return RecyclerView.NO_POSITION;
        }
        return recyclerView.getChildAdapterPosition(child);
    }

    private int findPositionAt(float x, float y) {
        int direct = findDirectPositionAt(x, y);
        if (direct != RecyclerView.NO_POSITION) {
            return direct;
        }
        // Finger in a gutter/gap or just past the last row: snap to the nearest visible child so
        // edge auto-scrolling keeps extending the range smoothly.
        int bestPosition = RecyclerView.NO_POSITION;
        float bestDistance = Float.MAX_VALUE;
        int childCount = recyclerView.getChildCount();
        for (int i = 0; i < childCount; i++) {
            View candidate = recyclerView.getChildAt(i);
            if (candidate == null) {
                continue;
            }
            float centerX = candidate.getLeft() + candidate.getWidth() * 0.5f;
            float centerY = candidate.getTop() + candidate.getHeight() * 0.5f;
            float dx = x - centerX;
            float dy = y - centerY;
            float distance = dx * dx + dy * dy;
            if (distance < bestDistance) {
                int position = recyclerView.getChildAdapterPosition(candidate);
                if (position != RecyclerView.NO_POSITION) {
                    bestDistance = distance;
                    bestPosition = position;
                }
            }
        }
        return bestPosition;
    }
}
