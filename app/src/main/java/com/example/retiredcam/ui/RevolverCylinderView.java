package com.example.retiredcam.ui;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import com.example.retiredcam.logic.FilmStyle;
import com.example.retiredcam.logic.RevolverPhysics;

import java.util.Random;

/**
 * Hero fluted revolver cylinder. The centre hub is the shutter button; the ring supports inertial
 * spins, long-press reload, and direct chamber tap-to-index. All static shaders and paths are
 * cached in onSizeChanged so onDraw performs no heap allocations.
 */
public class RevolverCylinderView extends View {

    public interface OnCylinderListener {
        void onTick();

        void onChamberSelected(int chamberIndex);

        void onReloadRequested();

        void onShutterPressed();
    }

    private static final int MODE_IDLE = 0;
    private static final int MODE_INERTIA = 1;
    private static final int MODE_SNAP = 2;
    private static final int MODE_SPIN = 3;

    private static final float FRICTION_PER_SECOND = 2.55f;
    private static final float MIN_FLING_VELOCITY = 32f;
    private static final float MAX_FLING_VELOCITY = 2600f;
    private static final long MAX_INERTIA_NANOS = 4_200_000_000L;
    private static final float FLUTE_DEPTH = 0.105f;
    private static final int FLUTE_SEGMENTS = 12;
    private static final float TOP_CHAMBER_PRESS_DEPTH = 0.060f;
    private static final int KNURL_GROOVE_COUNT = 28;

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

    private boolean shutterEnabled;
    private boolean liveMode;
    private boolean topChamberPressed;
    private float topChamberPressProgress;
    private ValueAnimator topChamberPressAnimator;
    private final boolean[] spentPrimers = new boolean[RevolverPhysics.SECTOR_COUNT];
    private final FilmStyle[] chamberStyles = new FilmStyle[RevolverPhysics.SECTOR_COUNT];

    private boolean pointerDown;
    private boolean dragging;
    private boolean longPressFired;
    private boolean topChamberCandidate;
    private int activePointerId = MotionEvent.INVALID_POINTER_ID;
    private float downX;
    private float downY;
    private float lastTouchAngle;
    private long lastMoveNanos;
    private float smoothedDragVelocity;

    // Geometry cached in onSizeChanged.
    private float centerX;
    private float centerY;
    private float radius;
    private float chamberOrbitRadius;
    private float chamberRecessRadius;
    private float brassRadius;
    private float primerRadius;
    private float hubCollarRadius;
    private float hubAxleRadius;
    private float topKnurlRadius;
    private final float[] chamberLocalX = new float[RevolverPhysics.SECTOR_COUNT];
    private final float[] chamberLocalY = new float[RevolverPhysics.SECTOR_COUNT];
    private float[] latheRadii = new float[0];

    // Static paths cached in onSizeChanged.
    private final Path flutedPath = new Path();
    private final Path fluteGroovePath = new Path();
    private final Path fluteHighlightPath = new Path();
    private final Path pointerPath = new Path();
    private final Path pointerHighlightPath = new Path();
    private final Path pointerAccentPath = new Path();
    private final Path topKnurlTicksPath = new Path();

    // Cached paints/shaders.
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bodySteelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bodyVignettePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint latheHighlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint latheShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fluteGroovePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fluteHighlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimBevelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimHighlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimDarkEdgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint chamberRecessPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chamberBevelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chamberHolePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint brassPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint brassRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint brassGroovePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint brassHighlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint primerFreshPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint primerSpentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint primerDentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint primerRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint headstampPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint headstampHighlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint topKnurlPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint topKnurlTicksPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint topAccentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint topPressedShadePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint hubCollarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hubCollarBevelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hubSeatPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hubAxlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hubAxleBevelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hubAxleRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hubAxlePinPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint pointerShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pointerBodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pointerEdgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pointerHighlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pointerAccentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Runnable frameRunnable = this::onAnimationFrame;

    private final Runnable longPressRunnable = new Runnable() {
        @Override
        public void run() {
            if (!pointerDown || dragging || longPressFired || topChamberCandidate) {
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
        FilmStyle[] defaults = FilmStyle.values();
        System.arraycopy(defaults, 0, chamberStyles, 0, Math.min(defaults.length, chamberStyles.length));
        setClickable(true);
        setFocusable(true);
        setupBasePaints();
    }

    private void setupBasePaints() {
        shadowPaint.setStyle(Paint.Style.FILL);
        bodySteelPaint.setStyle(Paint.Style.FILL);
        bodyVignettePaint.setStyle(Paint.Style.FILL);

        latheHighlightPaint.setStyle(Paint.Style.STROKE);
        latheHighlightPaint.setColor(0x18FFFFFF);
        latheHighlightPaint.setStrokeWidth(Math.max(0.8f * density, 0.8f));
        latheShadowPaint.setStyle(Paint.Style.STROKE);
        latheShadowPaint.setColor(0x30000000);
        latheShadowPaint.setStrokeWidth(Math.max(0.8f * density, 1f));

        fluteGroovePaint.setStyle(Paint.Style.STROKE);
        fluteGroovePaint.setStrokeCap(Paint.Cap.ROUND);
        fluteGroovePaint.setColor(0xA6050607);

        fluteHighlightPaint.setStyle(Paint.Style.STROKE);
        fluteHighlightPaint.setStrokeCap(Paint.Cap.ROUND);
        fluteHighlightPaint.setColor(0x3ADDE7F2);

        rimBevelPaint.setStyle(Paint.Style.STROKE);
        rimHighlightPaint.setStyle(Paint.Style.STROKE);
        rimHighlightPaint.setColor(0x4DEAF3FC);
        rimDarkEdgePaint.setStyle(Paint.Style.STROKE);
        rimDarkEdgePaint.setColor(0xF20A0B0D);

        chamberRecessPaint.setStyle(Paint.Style.FILL);
        chamberBevelPaint.setStyle(Paint.Style.STROKE);
        chamberHolePaint.setStyle(Paint.Style.FILL);
        brassPaint.setStyle(Paint.Style.FILL);
        brassRimPaint.setStyle(Paint.Style.STROKE);
        brassGroovePaint.setStyle(Paint.Style.STROKE);
        brassHighlightPaint.setStyle(Paint.Style.STROKE);
        primerFreshPaint.setStyle(Paint.Style.FILL);
        primerSpentPaint.setStyle(Paint.Style.FILL);
        primerDentPaint.setStyle(Paint.Style.FILL);
        primerRingPaint.setStyle(Paint.Style.STROKE);
        headstampPaint.setStyle(Paint.Style.FILL);
        headstampPaint.setTextAlign(Paint.Align.CENTER);
        headstampPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        headstampPaint.setColor(0xD12A1D0C);
        headstampHighlightPaint.setStyle(Paint.Style.FILL);
        headstampHighlightPaint.setTextAlign(Paint.Align.CENTER);
        headstampHighlightPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        headstampHighlightPaint.setColor(0x45FFE8B5);

        topKnurlPaint.setStyle(Paint.Style.FILL);
        topKnurlTicksPaint.setStyle(Paint.Style.STROKE);
        topKnurlTicksPaint.setStrokeCap(Paint.Cap.ROUND);
        topKnurlTicksPaint.setColor(0x7A16120C);
        topAccentPaint.setStyle(Paint.Style.STROKE);
        topAccentPaint.setColor(0xE6FF6B00);
        topPressedShadePaint.setStyle(Paint.Style.FILL);
        topPressedShadePaint.setColor(0xFF000000);

        hubCollarPaint.setStyle(Paint.Style.FILL);
        hubCollarBevelPaint.setStyle(Paint.Style.STROKE);
        hubSeatPaint.setStyle(Paint.Style.FILL);
        hubSeatPaint.setColor(0xFF060708);
        hubAxlePaint.setStyle(Paint.Style.FILL);
        hubAxleBevelPaint.setStyle(Paint.Style.STROKE);
        hubAxleRingPaint.setStyle(Paint.Style.STROKE);
        hubAxleRingPaint.setColor(0x55DDE6F0);
        hubAxlePinPaint.setStyle(Paint.Style.FILL);

        pointerShadowPaint.setStyle(Paint.Style.FILL);
        pointerShadowPaint.setColor(0xA6000000);
        pointerBodyPaint.setStyle(Paint.Style.FILL);
        pointerEdgePaint.setStyle(Paint.Style.STROKE);
        pointerEdgePaint.setColor(0xF20A0B0D);
        pointerHighlightPaint.setStyle(Paint.Style.STROKE);
        pointerHighlightPaint.setStrokeCap(Paint.Cap.ROUND);
        pointerHighlightPaint.setColor(0x8ADCE7F3);
        pointerAccentPaint.setStyle(Paint.Style.FILL);
        pointerAccentPaint.setColor(0xFFFF6B00);
    }

    public void setOnCylinderListener(OnCylinderListener listener) {
        this.listener = listener;
    }

    public void setChamberStyles(FilmStyle[] styles) {
        if (styles == null) {
            return;
        }
        for (int i = 0; i < chamberStyles.length; i++) {
            chamberStyles[i] = i < styles.length ? styles[i] : null;
        }
        invalidate();
    }

    public void setLiveMode(boolean live) {
        if (liveMode != live) {
            liveMode = live;
            invalidate();
        }
    }

    public boolean toggleLiveMode() {
        liveMode = !liveMode;
        invalidate();
        return liveMode;
    }

    public boolean isLiveMode() {
        return liveMode;
    }

    public void markChamberSpent(int chamberIndex) {
        if (chamberIndex >= 0 && chamberIndex < spentPrimers.length && !spentPrimers[chamberIndex]) {
            spentPrimers[chamberIndex] = true;
            invalidate();
        }
    }

    public boolean isChamberSpent(int chamberIndex) {
        return chamberIndex >= 0 && chamberIndex < spentPrimers.length && spentPrimers[chamberIndex];
    }

    public void setSpentPrimers(boolean[] spent) {
        for (int i = 0; i < spentPrimers.length; i++) {
            spentPrimers[i] = spent != null && i < spent.length && spent[i];
        }
        invalidate();
    }

    public void resetPrimers() {
        for (int i = 0; i < spentPrimers.length; i++) {
            spentPrimers[i] = false;
        }
        invalidate();
    }

    public void setShutterEnabled(boolean enabled) {
        if (shutterEnabled != enabled) {
            shutterEnabled = enabled;
            if (!enabled && topChamberPressed) {
                topChamberPressed = false;
                animateTopChamberPressTo(0f);
            }
            invalidate();
        }
    }

    public boolean isShutterEnabled() {
        return shutterEnabled;
    }

    private void resetTopChamberPressImmediately() {
        if (topChamberPressAnimator != null) {
            topChamberPressAnimator.cancel();
            topChamberPressAnimator = null;
        }
        topChamberPressed = false;
        topChamberPressProgress = 0f;
    }

    /**
     * Stops all movement and snaps to the nearest aligned chamber.
     */
    public int settleNow() {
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
        resetTopChamberPressImmediately();
        angularVelocityDegPerSec = 0f;
        forceNextSelectionNotification = true;
        float base = Math.round(angleDeg / RevolverPhysics.DEGREES_PER_SECTOR) * RevolverPhysics.DEGREES_PER_SECTOR;
        startSnapMotion(base + RevolverPhysics.DEGREES_PER_SECTOR, 300L, System.nanoTime(), false);
    }

    /**
     * Reload resets all six primers and plays a fast multi-turn spin. Always reports the settled
     * chamber because reload also reshuffles the style layout.
     */
    public void spinReload() {
        cancelCallbacksForInteraction();
        resetTopChamberPressImmediately();
        angularVelocityDegPerSec = 0f;
        resetPrimers();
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
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY
                ? MeasureSpec.getSize(heightMeasureSpec)
                : width;
        setMeasuredDimension(resolveSize(width, widthMeasureSpec), resolveSize(height, heightMeasureSpec));
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        centerX = width * 0.5f;
        centerY = height * 0.5f;
        radius = Math.min(width, height) * 0.49f;
        if (radius <= 0f) {
            return;
        }
        chamberOrbitRadius = radius * 0.60f;
        chamberRecessRadius = radius * 0.235f;
        topKnurlRadius = chamberRecessRadius * 1.13f;
        brassRadius = chamberRecessRadius * 0.72f;
        primerRadius = brassRadius * 0.36f;
        hubCollarRadius = radius * 0.305f;
        hubAxleRadius = radius * 0.225f;

        buildFlutedPath();
        buildFluteGrooves();
        buildChamberCoordinates();
        buildTopKnurlTicks();
        buildPointerPaths();
        buildShaders();
    }

    private void buildTopKnurlTicks() {
        topKnurlTicksPath.reset();
        float inner = topKnurlRadius * 0.90f;
        float outer = topKnurlRadius * 1.035f;
        for (int i = 0; i < KNURL_GROOVE_COUNT; i++) {
            double angle = (Math.PI * 2.0 * i) / KNURL_GROOVE_COUNT;
            double sin = Math.sin(angle);
            double cos = Math.cos(angle);
            topKnurlTicksPath.moveTo((float) (sin * inner), (float) (-cos * inner));
            topKnurlTicksPath.lineTo((float) (sin * outer), (float) (-cos * outer));
        }
    }

    private void buildFlutedPath() {
        flutedPath.reset();
        double step = (Math.PI * 2.0) / FLUTE_SEGMENTS;
        double d = FLUTE_DEPTH;
        double startTheta = 0.0;
        double r0 = radius * (1.0 - d * square(Math.sin(3.0 * startTheta)));
        double x0 = r0 * Math.sin(startTheta);
        double y0 = -r0 * Math.cos(startTheta);
        flutedPath.moveTo(centerX + (float) x0, centerY + (float) y0);

        for (int i = 0; i < FLUTE_SEGMENTS; i++) {
            double t0 = i * step;
            double t1 = (i + 1) * step;
            double[] p0 = flutedPoint(t0, d);
            double[] p1 = flutedPoint(t1, d);
            double[] d0 = flutedDerivative(t0, d);
            double[] d1 = flutedDerivative(t1, d);
            double k = step / 3.0;
            float c1x = centerX + (float) (p0[0] + d0[0] * k);
            float c1y = centerY + (float) (p0[1] + d0[1] * k);
            float c2x = centerX + (float) (p1[0] - d1[0] * k);
            float c2y = centerY + (float) (p1[1] - d1[1] * k);
            float ex = centerX + (float) p1[0];
            float ey = centerY + (float) p1[1];
            flutedPath.cubicTo(c1x, c1y, c2x, c2y, ex, ey);
        }
        flutedPath.close();
    }

    private double[] flutedPoint(double theta, double depth) {
        double r = radius * (1.0 - depth * square(Math.sin(3.0 * theta)));
        return new double[]{r * Math.sin(theta), -r * Math.cos(theta)};
    }

    private double[] flutedDerivative(double theta, double depth) {
        double r = radius * (1.0 - depth * square(Math.sin(3.0 * theta)));
        double dr = -radius * depth * 3.0 * Math.sin(6.0 * theta);
        double sin = Math.sin(theta);
        double cos = Math.cos(theta);
        return new double[]{dr * sin + r * cos, -dr * cos + r * sin};
    }

    private static double square(double value) {
        return value * value;
    }

    private void buildFluteGrooves() {
        fluteGroovePath.reset();
        fluteHighlightPath.reset();
        float outer = radius * (1f - FLUTE_DEPTH * 0.94f);
        float inner = radius * 0.725f;
        float highlightOuter = radius * 0.885f;
        float highlightInner = radius * 0.765f;
        for (int index = 0; index < RevolverPhysics.SECTOR_COUNT; index++) {
            double angle = Math.toRadians(30.0 + index * 60.0);
            double sin = Math.sin(angle);
            double cos = Math.cos(angle);
            fluteGroovePath.moveTo(centerX + (float) (sin * outer), centerY - (float) (cos * outer));
            fluteGroovePath.lineTo(centerX + (float) (sin * inner), centerY - (float) (cos * inner));
            double highlightAngle = angle + Math.toRadians(2.1);
            fluteHighlightPath.moveTo(centerX + (float) (Math.sin(highlightAngle) * highlightOuter),
                    centerY - (float) (Math.cos(highlightAngle) * highlightOuter));
            fluteHighlightPath.lineTo(centerX + (float) (Math.sin(highlightAngle) * highlightInner),
                    centerY - (float) (Math.cos(highlightAngle) * highlightInner));
        }
    }

    private void buildChamberCoordinates() {
        for (int index = 0; index < RevolverPhysics.SECTOR_COUNT; index++) {
            double theta = Math.toRadians(-index * RevolverPhysics.DEGREES_PER_SECTOR);
            chamberLocalX[index] = centerX + (float) Math.sin(theta) * chamberOrbitRadius;
            chamberLocalY[index] = centerY - (float) Math.cos(theta) * chamberOrbitRadius;
        }
    }

    private void buildPointerPaths() {
        float tipY = centerY - chamberOrbitRadius - topKnurlRadius - radius * 0.015f;
        float topY = centerY - radius * 1.015f;
        float topInsetY = topY + radius * 0.018f;
        float shoulderY = centerY - radius * 0.885f;
        float baseHalf = radius * 0.092f;
        float shoulderHalf = radius * 0.058f;

        pointerPath.reset();
        pointerPath.moveTo(centerX, topY);
        pointerPath.lineTo(centerX + baseHalf, topInsetY);
        pointerPath.lineTo(centerX + shoulderHalf, shoulderY);
        pointerPath.lineTo(centerX, tipY);
        pointerPath.lineTo(centerX - shoulderHalf, shoulderY);
        pointerPath.lineTo(centerX - baseHalf, topInsetY);
        pointerPath.close();

        pointerHighlightPath.reset();
        pointerHighlightPath.moveTo(centerX - baseHalf * 0.66f, topInsetY + radius * 0.012f);
        pointerHighlightPath.lineTo(centerX - shoulderHalf * 0.62f, shoulderY - radius * 0.008f);
        pointerHighlightPath.lineTo(centerX - radius * 0.007f, tipY - radius * 0.036f);

        pointerAccentPath.reset();
        pointerAccentPath.moveTo(centerX, tipY);
        pointerAccentPath.lineTo(centerX - radius * 0.017f, tipY - radius * 0.034f);
        pointerAccentPath.lineTo(centerX + radius * 0.017f, tipY - radius * 0.034f);
        pointerAccentPath.close();
    }

    private void buildShaders() {
        shadowPaint.setShader(new RadialGradient(
                centerX, centerY + radius * 0.03f, radius * 1.12f,
                new int[]{0xAA000000, 0x66000000, 0x00000000},
                new float[]{0.55f, 0.82f, 1f}, Shader.TileMode.CLAMP));

        bodySteelPaint.setShader(new SweepGradient(
                centerX, centerY,
                new int[]{
                        0xFF1A1D22, 0xFF4A525D, 0xFF7B8591, 0xFF3A414A,
                        0xFF181B1F, 0xFF14171A, 0xFF38404A, 0xFF6C7682,
                        0xFF343B43, 0xFF191C20, 0xFF1A1D22
                },
                new float[]{0f, 0.08f, 0.16f, 0.24f, 0.36f, 0.50f, 0.62f, 0.72f, 0.82f, 0.93f, 1f}));

        bodyVignettePaint.setShader(new RadialGradient(
                centerX - radius * 0.12f, centerY - radius * 0.14f, radius * 1.16f,
                new int[]{0x00000000, 0x10000000, 0x58000000, 0x99000000},
                new float[]{0f, 0.45f, 0.80f, 1f}, Shader.TileMode.CLAMP));

        latheRadii = new float[]{
                radius * 0.945f, radius * 0.885f, radius * 0.800f, radius * 0.705f,
                radius * 0.505f, radius * 0.405f, radius * 0.345f
        };

        fluteGroovePaint.setStrokeWidth(radius * 0.050f);
        fluteHighlightPaint.setStrokeWidth(Math.max(density, radius * 0.010f));

        rimBevelPaint.setStrokeWidth(radius * 0.056f);
        rimBevelPaint.setShader(new SweepGradient(
                centerX, centerY,
                new int[]{
                        0xFF9AA6B4, 0xFF3C444E, 0xFF111316, 0xFF5A6571,
                        0xFF9AA6B4, 0xFF2B3139, 0xFF8792A0, 0xFF9AA6B4
                },
                new float[]{0f, 0.13f, 0.27f, 0.44f, 0.56f, 0.74f, 0.89f, 1f}));
        rimHighlightPaint.setStrokeWidth(Math.max(1.1f * density, radius * 0.008f));
        rimDarkEdgePaint.setStrokeWidth(Math.max(1.4f * density, radius * 0.012f));

        chamberRecessPaint.setShader(new RadialGradient(
                -chamberRecessRadius * 0.25f, -chamberRecessRadius * 0.30f, chamberRecessRadius * 1.55f,
                new int[]{0xFF4B545F, 0xFF292E35, 0xFF111418, 0xFF050607},
                new float[]{0f, 0.32f, 0.68f, 1f}, Shader.TileMode.CLAMP));
        chamberBevelPaint.setStrokeWidth(chamberRecessRadius * 0.18f);
        chamberBevelPaint.setShader(new LinearGradient(
                -chamberRecessRadius, -chamberRecessRadius, chamberRecessRadius, chamberRecessRadius,
                new int[]{0xFF8C97A4, 0xFF434B55, 0xFF0C0E11, 0xFF5E6874},
                new float[]{0f, 0.35f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        chamberHolePaint.setShader(new RadialGradient(
                -chamberRecessRadius * 0.10f, -chamberRecessRadius * 0.12f, chamberRecessRadius * 1.05f,
                new int[]{0xFF191D22, 0xFF070809, 0xFF010101},
                new float[]{0f, 0.58f, 1f}, Shader.TileMode.CLAMP));

        brassPaint.setShader(new RadialGradient(
                -brassRadius * 0.32f, -brassRadius * 0.38f, brassRadius * 1.55f,
                new int[]{0xFFF6DFA3, 0xFFD8B874, 0xFFB5945B, 0xFF8C6E3B, 0xFF5D4729},
                new float[]{0f, 0.24f, 0.52f, 0.82f, 1f}, Shader.TileMode.CLAMP));
        brassRimPaint.setStrokeWidth(brassRadius * 0.065f);
        brassRimPaint.setColor(0xFF4D3A20);
        brassGroovePaint.setStrokeWidth(brassRadius * 0.045f);
        brassGroovePaint.setColor(0x66402E18);
        brassHighlightPaint.setStrokeWidth(Math.max(1f * density, brassRadius * 0.035f));
        brassHighlightPaint.setColor(0x55FFF0C2);

        primerFreshPaint.setShader(new RadialGradient(
                -primerRadius * 0.28f, -primerRadius * 0.32f, primerRadius * 1.35f,
                new int[]{0xFFFFF7E8, 0xFFE3D3BD, 0xFFB49C80, 0xFF75614A},
                new float[]{0f, 0.35f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        primerSpentPaint.setShader(new RadialGradient(
                -primerRadius * 0.20f, -primerRadius * 0.25f, primerRadius * 1.30f,
                new int[]{0xFFB5A692, 0xFF897766, 0xFF645444, 0xFF3E3228},
                new float[]{0f, 0.35f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        primerDentPaint.setShader(new RadialGradient(
                0f, 0f, primerRadius * 0.48f,
                new int[]{0xFF050403, 0xFF15100B, 0xFF3B2E20},
                new float[]{0f, 0.62f, 1f}, Shader.TileMode.CLAMP));
        primerRingPaint.setStrokeWidth(Math.max(1f * density, primerRadius * 0.075f));
        primerRingPaint.setColor(0x99302418);
        headstampPaint.setTextSize(brassRadius * 0.43f);
        headstampHighlightPaint.setTextSize(brassRadius * 0.43f);

        int[] knurlColors = new int[KNURL_GROOVE_COUNT * 2 + 1];
        float[] knurlStops = new float[KNURL_GROOVE_COUNT * 2 + 1];
        int colorCount = KNURL_GROOVE_COUNT * 2;
        for (int i = 0; i < colorCount; i++) {
            knurlColors[i] = (i & 1) == 0 ? 0xFFD2AE68 : 0xFF74808D;
            knurlStops[i] = i / (float) colorCount;
        }
        knurlColors[colorCount] = knurlColors[0];
        knurlStops[colorCount] = 1f;
        topKnurlPaint.setShader(new SweepGradient(0f, 0f, knurlColors, knurlStops));
        topKnurlTicksPaint.setStrokeWidth(Math.max(0.9f * density, radius * 0.0075f));
        topAccentPaint.setStrokeWidth(Math.max(1.6f * density, radius * 0.012f));

        hubCollarPaint.setShader(new RadialGradient(
                centerX - hubCollarRadius * 0.25f, centerY - hubCollarRadius * 0.30f, hubCollarRadius * 1.65f,
                new int[]{0xFF9AA6B4, 0xFF5A6470, 0xFF2B3037, 0xFF101215, 0xFF060708},
                new float[]{0f, 0.30f, 0.58f, 0.82f, 1f}, Shader.TileMode.CLAMP));
        hubCollarBevelPaint.setStrokeWidth(hubCollarRadius * 0.075f);
        hubCollarBevelPaint.setShader(new LinearGradient(
                centerX - hubCollarRadius, centerY - hubCollarRadius,
                centerX + hubCollarRadius, centerY + hubCollarRadius,
                new int[]{0xFFB8C3D0, 0xFF4A525D, 0xFF0A0B0D, 0xFF59636E},
                new float[]{0f, 0.34f, 0.72f, 1f}, Shader.TileMode.CLAMP));

        hubAxlePaint.setShader(new RadialGradient(
                centerX - hubAxleRadius * 0.28f, centerY - hubAxleRadius * 0.32f, hubAxleRadius * 1.55f,
                new int[]{0xFFDDE5EE, 0xFF7B8794, 0xFF343B44, 0xFF111418},
                new float[]{0f, 0.35f, 0.75f, 1f}, Shader.TileMode.CLAMP));
        hubAxleBevelPaint.setStrokeWidth(hubAxleRadius * 0.060f);
        hubAxleBevelPaint.setShader(new LinearGradient(
                centerX - hubAxleRadius, centerY - hubAxleRadius,
                centerX + hubAxleRadius, centerY + hubAxleRadius,
                new int[]{0xFFE0E8F1, 0xFF5D6874, 0xFF13161A, 0xFF8591A0},
                new float[]{0f, 0.36f, 0.74f, 1f}, Shader.TileMode.CLAMP));
        hubAxleRingPaint.setStrokeWidth(Math.max(1f * density, hubAxleRadius * 0.020f));
        hubAxlePinPaint.setShader(new RadialGradient(
                centerX - hubAxleRadius * 0.08f, centerY - hubAxleRadius * 0.10f, hubAxleRadius * 0.32f,
                new int[]{0xFF252B33, 0xFF070809},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));

        float tipY = centerY - chamberOrbitRadius - topKnurlRadius - radius * 0.015f;
        float topY = centerY - radius * 1.015f;
        pointerBodyPaint.setShader(new LinearGradient(
                centerX, topY, centerX, tipY,
                new int[]{0xFF6F7A87, 0xFF3B434D, 0xFF1B1F24, 0xFF0B0D10},
                new float[]{0f, 0.38f, 0.75f, 1f}, Shader.TileMode.CLAMP));
        pointerEdgePaint.setStrokeWidth(Math.max(1f * density, radius * 0.008f));
        pointerHighlightPaint.setStrokeWidth(Math.max(1.1f * density, radius * 0.011f));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (radius <= 0f) {
            return;
        }
        // Fixed ambient/drop shadow first.
        canvas.drawCircle(centerX, centerY + radius * 0.03f, radius * 1.12f, shadowPaint);

        canvas.save();
        canvas.rotate(RevolverPhysics.normalizeAngle(angleDeg), centerX, centerY);

        // Fluted gunmetal body with rotating brushed-steel sweep.
        canvas.drawPath(flutedPath, bodySteelPaint);
        int bodyCheckpoint = canvas.save();
        canvas.clipPath(flutedPath);
        canvas.drawPath(flutedPath, bodyVignettePaint);

        for (int i = 0; i < latheRadii.length; i++) {
            canvas.drawCircle(centerX, centerY, latheRadii[i],
                    (i & 1) == 0 ? latheHighlightPaint : latheShadowPaint);
        }

        canvas.drawPath(fluteGroovePath, fluteGroovePaint);
        canvas.drawPath(fluteHighlightPath, fluteHighlightPaint);

        // Bevel band clipped inside the scalloped rim.
        canvas.drawPath(flutedPath, rimBevelPaint);
        canvas.drawPath(flutedPath, rimHighlightPaint);
        canvas.restoreToCount(bodyCheckpoint);
        canvas.drawPath(flutedPath, rimDarkEdgePaint);

        int topChamberIndex = RevolverPhysics.firingChamberIndex(angleDeg);
        for (int index = 0; index < RevolverPhysics.SECTOR_COUNT; index++) {
            canvas.save();
            canvas.translate(chamberLocalX[index], chamberLocalY[index]);
            drawChamber(canvas, index, index == topChamberIndex);
            canvas.restore();
        }

        drawHub(canvas);
        canvas.restore();

        // Fixed machined firing-pin / index pointer at 12 o'clock.
        canvas.save();
        canvas.translate(0f, radius * 0.012f);
        canvas.drawPath(pointerPath, pointerShadowPaint);
        canvas.restore();
        canvas.drawPath(pointerPath, pointerBodyPaint);
        canvas.drawPath(pointerPath, pointerEdgePaint);
        canvas.drawPath(pointerHighlightPath, pointerHighlightPaint);
        canvas.drawPath(pointerAccentPath, pointerAccentPaint);
    }

    private void drawChamber(Canvas canvas, int index, boolean isTop) {
        float press = isTop ? Math.max(0f, Math.min(1f, topChamberPressProgress)) : 0f;
        if (isTop) {
            canvas.save();
            float scale = 1f - TOP_CHAMBER_PRESS_DEPTH * press;
            canvas.scale(scale, scale);
            canvas.drawCircle(0f, 0f, topKnurlRadius, topKnurlPaint);
            canvas.drawPath(topKnurlTicksPath, topKnurlTicksPaint);
            canvas.drawCircle(0f, 0f, topKnurlRadius, topAccentPaint);
        }

        canvas.drawCircle(0f, 0f, chamberRecessRadius, chamberRecessPaint);
        canvas.drawCircle(0f, 0f, chamberRecessRadius - chamberBevelPaint.getStrokeWidth() * 0.5f,
                chamberBevelPaint);
        canvas.drawCircle(0f, 0f, chamberRecessRadius * 0.86f, chamberHolePaint);

        canvas.drawCircle(0f, 0f, brassRadius, brassPaint);
        canvas.drawCircle(0f, 0f, brassRadius - brassRimPaint.getStrokeWidth() * 0.5f, brassRimPaint);
        canvas.drawCircle(0f, 0f, brassRadius * 0.82f, brassGroovePaint);
        canvas.drawCircle(0f, 0f, brassRadius * 0.92f, brassHighlightPaint);

        boolean spent = spentPrimers[index];
        canvas.drawCircle(0f, 0f, primerRadius, spent ? primerSpentPaint : primerFreshPaint);
        canvas.drawCircle(0f, 0f, primerRadius, primerRingPaint);
        if (spent) {
            canvas.drawCircle(0f, 0f, primerRadius * 0.48f, primerDentPaint);
        }

        if (liveMode) {
            FilmStyle style = chamberStyles[index];
            if (style != null) {
                String code = style.getHeadstampCode();
                float baseline = brassRadius * 0.74f;
                canvas.drawText(code, brassRadius * 0.022f, baseline + brassRadius * 0.026f,
                        headstampHighlightPaint);
                canvas.drawText(code, 0f, baseline, headstampPaint);
            }
        }

        if (isTop) {
            if (press > 0f) {
                topPressedShadePaint.setAlpha(Math.round(92f * press));
                canvas.drawCircle(0f, 0f, topKnurlRadius, topPressedShadePaint);
            }
            canvas.restore();
        }
    }

    private void drawHub(Canvas canvas) {
        canvas.drawCircle(centerX, centerY, hubCollarRadius, hubCollarPaint);
        canvas.drawCircle(centerX, centerY, hubCollarRadius - hubCollarBevelPaint.getStrokeWidth() * 0.5f,
                hubCollarBevelPaint);
        canvas.drawCircle(centerX, centerY, hubAxleRadius * 1.12f, hubSeatPaint);
        canvas.drawCircle(centerX, centerY, hubAxleRadius, hubAxlePaint);
        canvas.drawCircle(centerX, centerY, hubAxleRadius - hubAxleBevelPaint.getStrokeWidth() * 0.5f,
                hubAxleBevelPaint);
        canvas.drawCircle(centerX, centerY, hubAxleRadius * 0.72f, hubAxleRingPaint);
        canvas.drawCircle(centerX, centerY, hubAxleRadius * 0.24f, hubAxlePinPaint);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) {
            return false;
        }
        switch (event.getActionMasked()) {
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
        if (topChamberPressed) {
            topChamberPressed = false;
            animateTopChamberPressTo(0f);
        }
        angularVelocityDegPerSec = 0f;
        motionMode = MODE_IDLE;
        pointerDown = true;
        dragging = false;
        longPressFired = false;
        activePointerId = event.getPointerId(0);
        downX = event.getX(0);
        downY = event.getY(0);
        lastMoveNanos = System.nanoTime();
        smoothedDragVelocity = 0f;

        topChamberCandidate = shutterEnabled && isTopFireTouch(downX, downY);
        if (topChamberCandidate) {
            topChamberPressed = true;
            animateTopChamberPressTo(1f);
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        }

        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        if (topChamberCandidate) {
            return;
        }

        lastTouchAngle = touchAngle(downX, downY);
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

        if (topChamberCandidate) {
            float moveX = x - downX;
            float moveY = y - downY;
            if (moveX * moveX + moveY * moveY <= touchSlop * touchSlop) {
                return;
            }
            // Swiping may begin anywhere, including on the top shutter cartridge.
            topChamberCandidate = false;
            if (topChamberPressed) {
                topChamberPressed = false;
                animateTopChamberPressTo(0f);
            }
            dragging = true;
            removeCallbacks(longPressRunnable);
            lastTouchAngle = touchAngle(x, y);
            lastMoveNanos = System.nanoTime();
            smoothedDragVelocity = 0f;
            return;
        }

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
        boolean wasTopCandidate = topChamberCandidate;
        boolean wasTopPressed = topChamberPressed;
        pointerDown = false;
        dragging = false;
        longPressFired = false;
        topChamberCandidate = false;
        topChamberPressed = false;
        activePointerId = MotionEvent.INVALID_POINTER_ID;

        if (!wasDown) {
            return;
        }
        if (wasTopCandidate) {
            animateTopChamberPressTo(0f);
            if (wasTopPressed && shutterEnabled && isTopFireTouch(event.getX(), event.getY())) {
                performClick();
                if (listener != null) {
                    listener.onShutterPressed();
                }
            }
            invalidate();
            return;
        }
        if (wasLongPress) {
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
            int selected = hitTestChamberAt(event.getX(), event.getY());
            if (selected >= 0) {
                selectChamberByTap(selected);
            }
        }
    }

    private void handleTouchCancel() {
        removeCallbacks(longPressRunnable);
        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(false);
        }
        boolean wasLongPress = longPressFired;
        boolean wasTopCandidate = topChamberCandidate;
        boolean wasDragging = dragging && !wasLongPress && !wasTopCandidate;
        pointerDown = false;
        dragging = false;
        longPressFired = false;
        topChamberCandidate = false;
        if (topChamberPressed) {
            topChamberPressed = false;
            animateTopChamberPressTo(0f);
        }
        activePointerId = MotionEvent.INVALID_POINTER_ID;
        if (wasTopCandidate) {
            invalidate();
            return;
        }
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

    private void selectChamberByTap(int chamberIndex) {
        float target = RevolverPhysics.targetAngleForChamber(angleDeg, chamberIndex);
        float delta = Math.abs(target - angleDeg);
        if (delta < 0.5f) {
            angleDeg = target;
            invalidate();
            notifySelectionIfNeeded();
            return;
        }
        long duration = Math.max(190L, Math.min(430L, 150L + (long) (delta * 1.45f)));
        startSnapMotion(target, duration, System.nanoTime(), false);
    }

    private int hitTestChamberAt(float x, float y) {
        return hitTestChamberAt(x, y, chamberRecessRadius);
    }

    private int hitTestChamberAt(float x, float y, float chamberRadius) {
        return RevolverPhysics.hitTestChamber(
                angleDeg, x - centerX, y - centerY, chamberOrbitRadius, chamberRadius);
    }

    private boolean isTopFireTouch(float x, float y) {
        int hit = hitTestChamberAt(x, y, topKnurlRadius * 1.06f);
        return hit >= 0 && hit == RevolverPhysics.firingChamberIndex(angleDeg);
    }

    private void animateTopChamberPressTo(float target) {
        if (topChamberPressAnimator != null) {
            topChamberPressAnimator.cancel();
        }
        if (Math.abs(target - topChamberPressProgress) < 0.001f) {
            topChamberPressProgress = target;
            invalidate();
            return;
        }
        topChamberPressAnimator = ValueAnimator.ofFloat(topChamberPressProgress, target);
        topChamberPressAnimator.setDuration(target > topChamberPressProgress ? 80L : 135L);
        topChamberPressAnimator.addUpdateListener(animation -> {
            topChamberPressProgress = (float) animation.getAnimatedValue();
            invalidate();
        });
        topChamberPressAnimator.start();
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
        return RevolverPhysics.firingChamberIndex(angle);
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
        topChamberCandidate = false;
        activePointerId = MotionEvent.INVALID_POINTER_ID;
        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(false);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelCallbacksForInteraction();
        resetTopChamberPressImmediately();
        motionMode = MODE_IDLE;
        angularVelocityDegPerSec = 0f;
        super.onDetachedFromWindow();
    }
}
