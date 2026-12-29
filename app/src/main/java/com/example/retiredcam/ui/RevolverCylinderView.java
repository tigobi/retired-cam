package com.example.retiredcam.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import com.example.retiredcam.logic.RevolverPhysics;

import java.util.Random;

/**
 * Custom revolver cylinder: six identical unmarked chambers, a fixed orange index notch,
 * inertial swipe spinning, 60-degree snapping, long-press reload, and programmatic animations.
 */
public class RevolverCylinderView extends View {

    public interface OnCylinderListener {
        void onTick();

        void onChamberSelected(int chamberIndex);

        void onReloadRequested();
    }

    private static final int MODE_IDLE = 0;
    private static final int MODE_INERTIA = 1;
    private static final int MODE_SNAP = 2;
    private static final int MODE_SPIN = 3;

    private static final float FRICTION_PER_SECOND = 2.55f;
    private static final float MIN_FLING_VELOCITY = 32f;
    private static final float MAX_FLING_VELOCITY = 2600f;
    private static final long MAX_INERTIA_NANOS = 4_200_000_000L;
    private static final int ACCENT_COLOR = 0xFFFF6B00;

    private final float density;
    private final float touchSlop;
    private final long longPressTimeout;

    private OnCylinderListener listener;
    private final Random random = new Random();

    private float angleDeg;
    private float angularVelocityDegPerSec;
    private int motionMode = MODE_IDLE;
    private float motionStartAngle;
    private float motionTargetAngle;
    private long motionStartNanos;
    private long motionLastFrameNanos;
    private float motionDurationMs;
    private long inertiaStartNanos;
    private boolean framePosted;
    private boolean forceNextSelectionNotification;

    private int lastNotifiedChamber = 0;

    private boolean pointerDown;
    private boolean dragging;
    private boolean longPressFired;
    private int activePointerId = MotionEvent.INVALID_POINTER_ID;
    private float downX;
    private float downY;
    private float lastTouchAngle;
    private long lastMoveNanos;
    private float smoothedDragVelocity;

    private float centerX;
    private float centerY;
    private float radius;
    private float chamberOrbitRadius;
    private float chamberRadius;
    private float hubRadius;

    private final Paint bodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chamberPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chamberRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chamberInnerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hubPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hubRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hubSlotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hubPinPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint notchPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clipPath = new Path();
    private final Path notchPath = new Path();

    private final Runnable frameRunnable = this::onAnimationFrame;

    private final Runnable longPressRunnable = new Runnable() {
        @Override
        public void run() {
            if (!pointerDown || dragging || longPressFired) {
                return;
            }
            longPressFired = true;
            angularVelocityDegPerSec = 0f;
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            if (listener != null) {
                listener.onReloadRequested();
            }
        }
    };

    public RevolverCylinderView(Context context) {
        this(context, null);
    }

    public RevolverCylinderView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public RevolverCylinderView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        density = context.getResources().getDisplayMetrics().density;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        longPressTimeout = ViewConfiguration.getLongPressTimeout();
        setClickable(true);
        setFocusable(true);
        setupPaints();
    }

    private void setupPaints() {
        bodyPaint.setStyle(Paint.Style.FILL);
        sheenPaint.setStyle(Paint.Style.FILL);
        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeCap(Paint.Cap.BUTT);
        edgePaint.setStyle(Paint.Style.STROKE);
        edgePaint.setColor(0xFF333333);
        edgePaint.setStrokeWidth(1.15f * density);
        chamberPaint.setStyle(Paint.Style.FILL);
        chamberRingPaint.setStyle(Paint.Style.STROKE);
        chamberInnerPaint.setStyle(Paint.Style.STROKE);
        chamberInnerPaint.setColor(0x66000000);
        hubPaint.setStyle(Paint.Style.FILL);
        hubRingPaint.setStyle(Paint.Style.STROKE);
        hubSlotPaint.setStyle(Paint.Style.STROKE);
        hubSlotPaint.setStrokeCap(Paint.Cap.ROUND);
        hubSlotPaint.setColor(0xFF090A0C);
        hubPinPaint.setStyle(Paint.Style.FILL);
        hubPinPaint.setColor(0xFF9AA2AC);
        notchPaint.setStyle(Paint.Style.FILL);
        notchPaint.setColor(ACCENT_COLOR);
    }

    public void setOnCylinderListener(OnCylinderListener listener) {
        this.listener = listener;
    }

    /**
     * Stops all movement and snaps to the nearest aligned chamber.
     * Used before taking a photo so that the selected style always matches the index notch.
     */
    public int settleNow() {
        // A programmatic advance/reload already has a committed destination; if the shutter is
        // pressed mid-animation, jump to that destination rather than snapping backward.
        boolean hasProgrammaticTarget = motionMode == MODE_SNAP || motionMode == MODE_SPIN;
        float destination = motionTargetAngle;
        cancelCallbacksForInteraction();
        angularVelocityDegPerSec = 0f;
        motionMode = MODE_IDLE;
        angleDeg = hasProgrammaticTarget ? destination : RevolverPhysics.snapTarget(angleDeg);
        invalidate();
        notifySelectionIfNeeded();
        return selectedChamberForAngle(angleDeg);
    }

    /**
     * Animates the cylinder clockwise by exactly one chamber (60 degrees).
     */
    public void advanceOneChamber() {
        cancelCallbacksForInteraction();
        angularVelocityDegPerSec = 0f;
        // The logical chamber advances before this animation starts; always report the settled
        // index even if the animation is interrupted and the cylinder later returns to the old slot.
        forceNextSelectionNotification = true;
        float base = Math.round(angleDeg / RevolverPhysics.DEGREES_PER_SECTOR) * RevolverPhysics.DEGREES_PER_SECTOR;
        startSnapMotion(base + RevolverPhysics.DEGREES_PER_SECTOR, 260L, System.nanoTime(), false);
    }

    /**
     * Plays a fast multi-turn reload spin and notifies the settled chamber even if it matches
     * the previously reported index (important because a reload also reshuffles chamber contents).
     */
    public void spinReload() {
        cancelCallbacksForInteraction();
        angularVelocityDegPerSec = 0f;
        forceNextSelectionNotification = true;
        float base = Math.round(angleDeg / RevolverPhysics.DEGREES_PER_SECTOR) * RevolverPhysics.DEGREES_PER_SECTOR;
        int fullTurns = 2 + random.nextInt(2);
        int extraChambers = random.nextInt(RevolverPhysics.SECTOR_COUNT);
        float target = base + (fullTurns * RevolverPhysics.SECTOR_COUNT + extraChambers)
                * RevolverPhysics.DEGREES_PER_SECTOR;
        long now = System.nanoTime();
        motionMode = MODE_SPIN;
        motionStartAngle = angleDeg;
        motionTargetAngle = target;
        motionStartNanos = now;
        motionDurationMs = 1050f + extraChambers * 28f + random.nextInt(130);
        scheduleFrame();
    }

    public int getSelectedChamber() {
        return selectedChamberForAngle(angleDeg);
    }

    public void setListener(OnCylinderListener listener) {
        this.listener = listener;
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        centerX = width * 0.5f;
        centerY = height * 0.5f;
        radius = Math.min(width, height) * 0.39f;
        if (radius <= 0f) {
            return;
        }
        chamberOrbitRadius = radius * 0.60f;
        chamberRadius = radius * 0.225f;
        hubRadius = radius * 0.175f;

        bodyPaint.setShader(new RadialGradient(
                centerX - radius * 0.34f,
                centerY - radius * 0.40f,
                radius * 1.72f,
                new int[]{0xFF646B74, 0xFF3B4047, 0xFF202328, 0xFF0C0D0F},
                new float[]{0f, 0.32f, 0.68f, 1f},
                Shader.TileMode.CLAMP));

        sheenPaint.setShader(new SweepGradient(
                centerX, centerY,
                new int[]{
                        0x00FFFFFF, 0x24FFFFFF, 0x00FFFFFF, 0x10FFFFFF,
                        0x00FFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x18FFFFFF, 0x00FFFFFF
                },
                new float[]{0f, 0.08f, 0.18f, 0.34f, 0.50f, 0.66f, 0.80f, 0.89f, 1f}));

        rimPaint.setStrokeWidth(Math.max(2.2f * density, radius * 0.060f));
        rimPaint.setShader(new SweepGradient(
                centerX, centerY,
                new int[]{0xFF1B1E22, 0xFF79818C, 0xFF2A2E34, 0xFF0D0F11, 0xFF6B737E, 0xFF1B1E22},
                new float[]{0f, 0.18f, 0.40f, 0.62f, 0.84f, 1f}));

        chamberPaint.setShader(new RadialGradient(
                -chamberRadius * 0.22f, -chamberRadius * 0.26f, chamberRadius * 1.48f,
                new int[]{0xFF313740, 0xFF111419, 0xFF030405},
                new float[]{0f, 0.56f, 1f},
                Shader.TileMode.CLAMP));

        chamberRingPaint.setStrokeWidth(chamberRadius * 0.17f);
        chamberRingPaint.setShader(new LinearGradient(
                -chamberRadius, -chamberRadius, chamberRadius, chamberRadius,
                new int[]{0xFF7B838E, 0xFF343A42, 0xFF0A0C0E, 0xFF4A515B},
                new float[]{0f, 0.34f, 0.72f, 1f},
                Shader.TileMode.CLAMP));

        chamberInnerPaint.setStrokeWidth(Math.max(1f, chamberRadius * 0.055f));

        hubPaint.setShader(new RadialGradient(
                centerX - radius * 0.055f, centerY - radius * 0.065f, hubRadius * 1.5f,
                new int[]{0xFF6B727C, 0xFF333840, 0xFF15171B, 0xFF070809},
                new float[]{0f, 0.38f, 0.76f, 1f},
                Shader.TileMode.CLAMP));

        hubRingPaint.setStrokeWidth(Math.max(1.2f * density, hubRadius * 0.16f));
        hubRingPaint.setShader(new LinearGradient(
                centerX - hubRadius, centerY - hubRadius, centerX + hubRadius, centerY + hubRadius,
                0xFF0A0B0D, 0xFF6F7782, Shader.TileMode.CLAMP));

        hubSlotPaint.setStrokeWidth(Math.max(1.6f * density, radius * 0.040f));

        notchPath.reset();
        float tipY = centerY - radius * 0.972f;
        float baseY = centerY - radius * 1.205f;
        float halfWidth = radius * 0.128f;
        notchPath.moveTo(centerX, tipY);
        notchPath.lineTo(centerX - halfWidth, baseY);
        notchPath.lineTo(centerX + halfWidth, baseY);
        notchPath.close();

        clipPath.reset();
        clipPath.addCircle(centerX, centerY, radius, Path.Direction.CW);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (radius <= 0f) {
            return;
        }
        float drawAngle = RevolverPhysics.normalizeAngle(angleDeg);

        canvas.save();
        canvas.rotate(drawAngle, centerX, centerY);

        canvas.drawCircle(centerX, centerY, radius, bodyPaint);

        int checkpoint = canvas.save();
        canvas.clipPath(clipPath);
        canvas.drawCircle(centerX, centerY, radius, sheenPaint);
        canvas.restoreToCount(checkpoint);

        float rimInset = rimPaint.getStrokeWidth() * 0.5f;
        canvas.drawCircle(centerX, centerY, radius - rimInset, rimPaint);

        for (int index = 0; index < RevolverPhysics.SECTOR_COUNT; index++) {
            double theta = Math.toRadians(-index * RevolverPhysics.DEGREES_PER_SECTOR);
            float chamberX = centerX + (float) Math.sin(theta) * chamberOrbitRadius;
            float chamberY = centerY - (float) Math.cos(theta) * chamberOrbitRadius;
            canvas.save();
            canvas.translate(chamberX, chamberY);
            canvas.drawCircle(0f, 0f, chamberRadius, chamberPaint);
            canvas.drawCircle(0f, 0f, chamberRadius, chamberRingPaint);
            canvas.drawCircle(0f, 0f, chamberRadius * 0.74f, chamberInnerPaint);
            canvas.restore();
        }

        canvas.drawCircle(centerX, centerY, hubRadius, hubPaint);
        canvas.drawCircle(centerX, centerY, hubRadius, hubRingPaint);
        float slotHalf = hubRadius * 0.56f;
        canvas.drawLine(centerX - slotHalf, centerY, centerX + slotHalf, centerY, hubSlotPaint);
        canvas.drawLine(centerX, centerY - slotHalf, centerX, centerY + slotHalf, hubSlotPaint);
        float pinRadius = hubRadius * 0.17f;
        canvas.drawCircle(centerX, centerY, pinRadius, hubPinPaint);

        canvas.restore();

        // Unrotated dark edge and orange index notch stay fixed at the top.
        canvas.drawCircle(centerX, centerY, radius - edgePaint.getStrokeWidth() * 0.5f, edgePaint);
        canvas.drawPath(notchPath, notchPaint);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) {
            return false;
        }
        int action = event.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                handleTouchDown(event);
                return true;
            case MotionEvent.ACTION_MOVE:
                handleTouchMove(event);
                return true;
            case MotionEvent.ACTION_UP:
                handleTouchUp(event);
                return true;
            case MotionEvent.ACTION_CANCEL:
                handleTouchCancel();
                return true;
            case MotionEvent.ACTION_POINTER_UP:
                int pointerIndex = event.getActionIndex();
                if (event.getPointerId(pointerIndex) == activePointerId) {
                    handleTouchCancel();
                }
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private void handleTouchDown(MotionEvent event) {
        cancelCallbacksForInteraction();
        angularVelocityDegPerSec = 0f;
        motionMode = MODE_IDLE;
        pointerDown = true;
        dragging = false;
        longPressFired = false;
        activePointerId = event.getPointerId(0);
        downX = event.getX(0);
        downY = event.getY(0);
        lastTouchAngle = touchAngle(event.getX(0), event.getY(0));
        lastMoveNanos = System.nanoTime();
        smoothedDragVelocity = 0f;
        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        removeCallbacks(longPressRunnable);
        postDelayed(longPressRunnable, longPressTimeout);
    }

    private void handleTouchMove(MotionEvent event) {
        if (!pointerDown || longPressFired) {
            return;
        }
        int pointerIndex = event.findPointerIndex(activePointerId);
        if (pointerIndex < 0) {
            return;
        }
        float x = event.getX(pointerIndex);
        float y = event.getY(pointerIndex);
        float dx = x - downX;
        float dy = y - downY;
        if (!dragging && dx * dx + dy * dy > touchSlop * touchSlop) {
            dragging = true;
            removeCallbacks(longPressRunnable);
        }
        if (!dragging) {
            return;
        }

        float currentTouchAngle = touchAngle(x, y);
        float delta = shortestSignedAngleDelta(currentTouchAngle - lastTouchAngle);
        lastTouchAngle = currentTouchAngle;
        if (delta == 0f) {
            return;
        }

        long now = System.nanoTime();
        float dtSeconds = Math.max(0.001f, Math.min(0.08f, (now - lastMoveNanos) / 1_000_000_000f));
        float instantVelocity = delta / dtSeconds;
        smoothedDragVelocity = smoothedDragVelocity * 0.58f + instantVelocity * 0.42f;
        lastMoveNanos = now;

        float oldAngle = angleDeg;
        angleDeg += delta;
        notifyTicks(oldAngle, angleDeg);
        invalidate();
    }

    private void handleTouchUp(MotionEvent event) {
        removeCallbacks(longPressRunnable);
        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(false);
        }
        boolean wasDown = pointerDown;
        boolean wasDragging = dragging;
        boolean wasLongPress = longPressFired;
        pointerDown = false;
        dragging = false;
        longPressFired = false;
        activePointerId = MotionEvent.INVALID_POINTER_ID;

        if (!wasDown) {
            return;
        }
        if (wasLongPress) {
            // If the reload request was ignored (for example during capture), restore alignment.
            if (motionMode == MODE_IDLE) {
                startSnapToNearest(160L);
            }
            invalidate();
            return;
        }
        if (wasDragging) {
            long idleNanos = System.nanoTime() - lastMoveNanos;
            float velocity = idleNanos > 150_000_000L ? 0f : smoothedDragVelocity;
            startInertiaOrSnap(velocity);
        } else {
            performClick();
            startSnapToNearest(180L);
        }
    }

    private void handleTouchCancel() {
        removeCallbacks(longPressRunnable);
        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(false);
        }
        boolean wasLongPress = longPressFired;
        boolean wasDragging = dragging && !wasLongPress;
        pointerDown = false;
        dragging = false;
        longPressFired = false;
        activePointerId = MotionEvent.INVALID_POINTER_ID;
        if (wasLongPress) {
            if (motionMode == MODE_IDLE) {
                startSnapToNearest(160L);
            }
            return;
        }
        if (wasDragging) {
            long idleNanos = System.nanoTime() - lastMoveNanos;
            float velocity = idleNanos > 150_000_000L ? 0f : smoothedDragVelocity;
            startInertiaOrSnap(velocity);
        } else {
            startSnapToNearest(160L);
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    private void startInertiaOrSnap(float velocityDegPerSec) {
        float clamped = Math.max(-MAX_FLING_VELOCITY, Math.min(MAX_FLING_VELOCITY, velocityDegPerSec));
        if (Math.abs(clamped) < 70f) {
            startSnapToNearest(180L);
            return;
        }
        angularVelocityDegPerSec = clamped;
        long now = System.nanoTime();
        motionMode = MODE_INERTIA;
        inertiaStartNanos = now;
        motionLastFrameNanos = now;
        scheduleFrame();
    }

    private void startSnapToNearest(long durationMs) {
        startSnapMotion(RevolverPhysics.snapTarget(angleDeg), durationMs, System.nanoTime(), false);
    }

    private void startSnapMotion(float targetAngle, long durationMs, long nowNanos, boolean forceNotify) {
        if (forceNotify) {
            forceNextSelectionNotification = true;
        }
        motionMode = MODE_SNAP;
        motionStartAngle = angleDeg;
        motionTargetAngle = targetAngle;
        motionStartNanos = nowNanos;
        motionDurationMs = (float) durationMs;
        scheduleFrame();
    }

    private void scheduleFrame() {
        if (!framePosted) {
            framePosted = true;
            postOnAnimation(frameRunnable);
        }
    }

    private void onAnimationFrame() {
        framePosted = false;
        long now = System.nanoTime();
        float oldAngle = angleDeg;

        if (motionMode == MODE_INERTIA) {
            float dt = Math.max(0.001f, Math.min(0.05f, (now - motionLastFrameNanos) / 1_000_000_000f));
            motionLastFrameNanos = now;
            angleDeg += angularVelocityDegPerSec * dt;
            angularVelocityDegPerSec = RevolverPhysics.velocityAfterDecay(
                    angularVelocityDegPerSec, dt, FRICTION_PER_SECOND);
            notifyTicks(oldAngle, angleDeg);
            boolean slow = Math.abs(angularVelocityDegPerSec) < MIN_FLING_VELOCITY;
            boolean timedOut = now - inertiaStartNanos > MAX_INERTIA_NANOS;
            if (slow || timedOut) {
                angularVelocityDegPerSec = 0f;
                startSnapMotion(RevolverPhysics.snapTarget(angleDeg), 190L, now, false);
            } else {
                invalidate();
                scheduleFrame();
            }
        } else if (motionMode == MODE_SNAP || motionMode == MODE_SPIN) {
            float elapsedMs = (now - motionStartNanos) / 1_000_000f;
            float fraction = motionDurationMs <= 0f ? 1f : Math.max(0f, Math.min(1f, elapsedMs / motionDurationMs));
            float eased;
            if (motionMode == MODE_SPIN) {
                float inverse = 1f - fraction;
                eased = 1f - inverse * inverse * inverse * inverse;
            } else {
                float inverse = 1f - fraction;
                eased = 1f - inverse * inverse * inverse;
            }
            angleDeg = motionStartAngle + (motionTargetAngle - motionStartAngle) * eased;
            notifyTicks(oldAngle, angleDeg);
            if (fraction >= 1f) {
                angleDeg = motionTargetAngle;
                finishMotion();
            } else {
                invalidate();
                scheduleFrame();
            }
        }
    }

    private void finishMotion() {
        motionMode = MODE_IDLE;
        angularVelocityDegPerSec = 0f;
        invalidate();
        notifySelectionIfNeeded();
    }

    private void notifySelectionIfNeeded() {
        int selected = selectedChamberForAngle(angleDeg);
        if (forceNextSelectionNotification || selected != lastNotifiedChamber) {
            forceNextSelectionNotification = false;
            lastNotifiedChamber = selected;
            if (listener != null) {
                listener.onChamberSelected(selected);
            }
        }
    }

    private void notifyTicks(float fromAngle, float toAngle) {
        int crossings = Math.abs(RevolverPhysics.countTickCrossings(fromAngle, toAngle));
        int emitted = Math.min(crossings, 3);
        for (int i = 0; i < emitted; i++) {
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            if (listener != null) {
                listener.onTick();
            }
        }
    }

    private int selectedChamberForAngle(float angle) {
        long sector = Math.round(angle / RevolverPhysics.DEGREES_PER_SECTOR);
        return (int) Math.floorMod(sector, (long) RevolverPhysics.SECTOR_COUNT);
    }

    private float touchAngle(float x, float y) {
        return (float) Math.toDegrees(Math.atan2(y - centerY, x - centerX));
    }

    private static float shortestSignedAngleDelta(float degrees) {
        float delta = degrees % 360f;
        if (delta > 180f) {
            delta -= 360f;
        } else if (delta < -180f) {
            delta += 360f;
        }
        return delta;
    }

    private void cancelCallbacksForInteraction() {
        removeCallbacks(longPressRunnable);
        removeCallbacks(frameRunnable);
        framePosted = false;
        pointerDown = false;
        dragging = false;
        longPressFired = false;
        activePointerId = MotionEvent.INVALID_POINTER_ID;
        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(false);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelCallbacksForInteraction();
        motionMode = MODE_IDLE;
        angularVelocityDegPerSec = 0f;
        super.onDetachedFromWindow();
    }
}
