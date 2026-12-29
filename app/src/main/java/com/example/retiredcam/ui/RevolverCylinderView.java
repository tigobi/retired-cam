package com.example.retiredcam.ui;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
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
 * Flat industrial revolver dial. Matte circular drum, precision perimeter ticks, six flat recessed
 * chambers with always-upright labels, and a top 12 o'clock cartridge that acts as the shutter.
 * All paints, paths and text metrics are cached; onDraw allocates nothing.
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
    private static final float TOP_CHAMBER_PRESS_DEPTH = 0.060f;
    private static final int DIAL_TICK_COUNT = 72;

    private static final int COLOR_DRUM_FILL = 0xFF141416;
    private static final int COLOR_DRUM_STROKE = 0xFF2E2E32;
    private static final int COLOR_DIAL_TICK = 0xFF26262A;
    private static final int COLOR_HUB_FILL = 0xFF0E0E10;
    private static final int COLOR_HUB_STROKE = 0xFF26262A;
    private static final int COLOR_PIVOT_DOT = 0xFF3A3A40;
    private static final int COLOR_BORE_FILL = 0xFF09090B;
    private static final int COLOR_BORE_STROKE = 0xFF2C2C32;
    private static final int COLOR_BRASS_INACTIVE = 0xFF7C6A47;
    private static final int COLOR_BRASS_ACTIVE = 0xFFA68D5B;
    private static final int COLOR_BRASS_FIRED = 0xFF4E4534;
    private static final int COLOR_EXTRACTOR_GROOVE = 0xFF40372A;
    private static final int COLOR_PRIMER_FILL = 0xFF1E1C19;
    private static final int COLOR_PRIMER_STROKE = 0xFF8A7957;
    private static final int COLOR_DENT = 0xFF0D0D0F;
    private static final int COLOR_ACTIVE_PRESSED_FILL = 0xFF2A1810;
    private static final int COLOR_ACCENT = 0xFFFF6B00;
    private static final int COLOR_LABEL_LIVE_ACTIVE = 0xFFECE6D8;
    private static final int COLOR_LABEL_LIVE_INACTIVE = 0xFFACA493;
    private static final int COLOR_INDICATOR_DOT = 0xFF66666B;
    private static final float PRIMER_RADIUS_TO_BORE_RATIO = 0.54f;
    private static final float LABEL_TEXT_SIZE_TO_BORE_RATIO = 0.24f;
    private static final float LABEL_LETTER_SPACING = 0.08f;
    private static final float LABEL_MAX_WIDTH_TO_INNER_PRIMER_RATIO = 1.65f;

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
    private boolean liveMode = true;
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
    private float chamberRadius;
    private float caseRimRadius;
    private float extractorGrooveRadius;
    private float primerRadius;
    private float innerPrimerRadius;
    private float dentRadius;
    private float activeRingRadius;
    private float topFireHitRadius;
    private float hubRadius;
    private float pivotRadius;
    private float indicatorDotRadius;
    private float labelCenteredBaseline;
    private float labelBaseTextSize;
    private float labelMaxWidth;
    private float indicatorDotY;
    private final float[] labelTextSizeByChamber = new float[RevolverPhysics.SECTOR_COUNT];
    private final float[] chamberLocalX = new float[RevolverPhysics.SECTOR_COUNT];
    private final float[] chamberLocalY = new float[RevolverPhysics.SECTOR_COUNT];

    // Static paths cached in onSizeChanged.
    private final Path dialTicksPath = new Path();
    private final Path topTickPath = new Path();

    // Flat solid-colour paints cached once.
    private final Paint drumFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint drumStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dialTickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hubFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hubStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pivotDotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint boreFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint boreStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint brassPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint extractorGroovePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint primerFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint primerStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint activeRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint topTickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint indicatorDotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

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
        setupPaints();
    }

    private void setupPaints() {
        float hairline = 1.2f * density;
        drumFillPaint.setStyle(Paint.Style.FILL);
        drumFillPaint.setColor(COLOR_DRUM_FILL);
        drumStrokePaint.setStyle(Paint.Style.STROKE);
        drumStrokePaint.setStrokeWidth(hairline);
        drumStrokePaint.setColor(COLOR_DRUM_STROKE);

        dialTickPaint.setStyle(Paint.Style.STROKE);
        dialTickPaint.setStrokeWidth(Math.max(1f, density));
        dialTickPaint.setColor(COLOR_DIAL_TICK);

        hubFillPaint.setStyle(Paint.Style.FILL);
        hubFillPaint.setColor(COLOR_HUB_FILL);
        hubStrokePaint.setStyle(Paint.Style.STROKE);
        hubStrokePaint.setStrokeWidth(Math.max(1f, density));
        hubStrokePaint.setColor(COLOR_HUB_STROKE);
        pivotDotPaint.setStyle(Paint.Style.FILL);
        pivotDotPaint.setColor(COLOR_PIVOT_DOT);

        boreFillPaint.setStyle(Paint.Style.FILL);
        boreFillPaint.setColor(COLOR_BORE_FILL);
        boreStrokePaint.setStyle(Paint.Style.STROKE);
        boreStrokePaint.setStrokeWidth(hairline);
        boreStrokePaint.setColor(COLOR_BORE_STROKE);
        brassPaint.setStyle(Paint.Style.FILL);
        brassPaint.setColor(COLOR_BRASS_INACTIVE);
        extractorGroovePaint.setStyle(Paint.Style.STROKE);
        extractorGroovePaint.setStrokeWidth(Math.max(1f, density));
        extractorGroovePaint.setColor(COLOR_EXTRACTOR_GROOVE);
        primerFillPaint.setStyle(Paint.Style.FILL);
        primerFillPaint.setColor(COLOR_PRIMER_FILL);
        primerStrokePaint.setStyle(Paint.Style.STROKE);
        primerStrokePaint.setStrokeWidth(Math.max(1f, density));
        primerStrokePaint.setColor(COLOR_PRIMER_STROKE);
        dentPaint.setStyle(Paint.Style.FILL);
        dentPaint.setColor(COLOR_DENT);
        activeRingPaint.setStyle(Paint.Style.STROKE);
        activeRingPaint.setStrokeWidth(2f * density);
        activeRingPaint.setColor(COLOR_ACCENT);
        topTickPaint.setStyle(Paint.Style.FILL);
        topTickPaint.setColor(COLOR_ACCENT);

        labelPaint.setStyle(Paint.Style.FILL);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        labelPaint.setLetterSpacing(LABEL_LETTER_SPACING);
        indicatorDotPaint.setStyle(Paint.Style.FILL);
        indicatorDotPaint.setColor(COLOR_INDICATOR_DOT);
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
        fitChamberLabelSizes();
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
        advanceByChambers(1);
    }

    /**
     * Animates clockwise by the requested number of chambers. LIVE fires use +1; BLIND fires use
     * the randomized 2-5 chamber jump so multiple detent ticks are seen and heard.
     */
    public void advanceByChambers(int chambers) {
        if (chambers <= 0) {
            throw new IllegalArgumentException("chambers must be positive: " + chambers);
        }
        cancelCallbacksForInteraction();
        resetTopChamberPressImmediately();
        angularVelocityDegPerSec = 0f;
        forceNextSelectionNotification = true;
        float base = Math.round(angleDeg / RevolverPhysics.DEGREES_PER_SECTOR) * RevolverPhysics.DEGREES_PER_SECTOR;
        float target = base + chambers * RevolverPhysics.DEGREES_PER_SECTOR;
        long duration = 260L + (chambers - 1) * 95L;
        startSnapMotion(target, duration, System.nanoTime(), false);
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
        chamberRadius = radius * 0.235f;
        caseRimRadius = chamberRadius * 0.82f;
        extractorGrooveRadius = caseRimRadius * 0.88f;
        primerRadius = chamberRadius * PRIMER_RADIUS_TO_BORE_RATIO;
        innerPrimerRadius = Math.max(0f, primerRadius - primerStrokePaint.getStrokeWidth());
        dentRadius = primerRadius * 0.36f;
        activeRingRadius = chamberRadius + 2.6f * density;
        topFireHitRadius = activeRingRadius + activeRingPaint.getStrokeWidth() * 0.5f + 2f * density;
        hubRadius = radius * 0.115f;
        pivotRadius = Math.max(1.8f * density, radius * 0.012f);
        indicatorDotRadius = 1.0f * density;

        buildDialTicks();
        buildTopTick();
        buildChamberCoordinates();

        labelBaseTextSize = chamberRadius * LABEL_TEXT_SIZE_TO_BORE_RATIO;
        labelMaxWidth = innerPrimerRadius * LABEL_MAX_WIDTH_TO_INNER_PRIMER_RATIO;
        fitChamberLabelSizes();
        labelPaint.setTextSize(labelBaseTextSize);
        Paint.FontMetrics metrics = labelPaint.getFontMetrics();
        labelCenteredBaseline = -(metrics.ascent + metrics.descent) * 0.5f;
        // Keep the spent dot tucked against the bottom of the dark primer, clear of the etch text.
        indicatorDotY = Math.max(labelCenteredBaseline + metrics.descent + indicatorDotRadius * 3f,
                innerPrimerRadius - indicatorDotRadius - 2f * density);
    }

    private void fitChamberLabelSizes() {
        if (labelBaseTextSize <= 0f || labelMaxWidth <= 0f) {
            return;
        }
        labelPaint.setTextSize(labelBaseTextSize);
        for (int i = 0; i < chamberStyles.length; i++) {
            FilmStyle style = chamberStyles[i];
            if (style == null) {
                labelTextSizeByChamber[i] = labelBaseTextSize;
                continue;
            }
            float measured = labelPaint.measureText(style.getDialLabel());
            if (measured > labelMaxWidth && measured > 0f) {
                labelTextSizeByChamber[i] = labelBaseTextSize * labelMaxWidth / measured;
            } else {
                labelTextSizeByChamber[i] = labelBaseTextSize;
            }
        }
    }

    private void buildDialTicks() {
        dialTicksPath.reset();
        float inner = radius - 9f * density;
        float outer = radius - 4f * density;
        for (int i = 0; i < DIAL_TICK_COUNT; i++) {
            double angle = (Math.PI * 2.0 * i) / DIAL_TICK_COUNT;
            double sin = Math.sin(angle);
            double cos = Math.cos(angle);
            dialTicksPath.moveTo(centerX + (float) (sin * inner), centerY - (float) (cos * inner));
            dialTicksPath.lineTo(centerX + (float) (sin * outer), centerY - (float) (cos * outer));
        }
    }

    private void buildTopTick() {
        float activeOuterRadius = activeRingRadius + activeRingPaint.getStrokeWidth() * 0.5f;
        float tipY = centerY - chamberOrbitRadius - activeOuterRadius - 2.5f * density;
        float tickHeight = 4f * density;
        float halfWidth = 2.6f * density;
        float baseY = tipY - tickHeight;
        topTickPath.reset();
        topTickPath.moveTo(centerX, tipY);
        topTickPath.lineTo(centerX - halfWidth, baseY);
        topTickPath.lineTo(centerX + halfWidth, baseY);
        topTickPath.close();
    }

    private void buildChamberCoordinates() {
        for (int index = 0; index < RevolverPhysics.SECTOR_COUNT; index++) {
            double theta = Math.toRadians(-index * RevolverPhysics.DEGREES_PER_SECTOR);
            chamberLocalX[index] = centerX + (float) Math.sin(theta) * chamberOrbitRadius;
            chamberLocalY[index] = centerY - (float) Math.cos(theta) * chamberOrbitRadius;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (radius <= 0f) {
            return;
        }
        float drawAngle = RevolverPhysics.normalizeAngle(angleDeg);
        int activeIndex = RevolverPhysics.firingChamberIndex(angleDeg);

        canvas.save();
        canvas.rotate(drawAngle, centerX, centerY);

        // Flat matte circular drum with precision perimeter knurl ticks.
        canvas.drawCircle(centerX, centerY, radius, drumFillPaint);
        canvas.drawPath(dialTicksPath, dialTickPaint);
        canvas.drawCircle(centerX, centerY, radius - drumStrokePaint.getStrokeWidth() * 0.5f,
                drumStrokePaint);

        // Understated concentric hub and pivot dot.
        canvas.drawCircle(centerX, centerY, hubRadius, hubFillPaint);
        canvas.drawCircle(centerX, centerY, hubRadius - hubStrokePaint.getStrokeWidth() * 0.5f,
                hubStrokePaint);
        canvas.drawCircle(centerX, centerY, pivotRadius, pivotDotPaint);

        // Six flat chambers; labels stay upright because each text block counter-rotates.
        for (int index = 0; index < RevolverPhysics.SECTOR_COUNT; index++) {
            canvas.save();
            canvas.translate(chamberLocalX[index], chamberLocalY[index]);
            drawChamber(canvas, index, index == activeIndex, drawAngle);
            canvas.restore();
        }
        canvas.restore();

        // Clean fixed orange triangle just above the active 12 o'clock chamber.
        canvas.drawPath(topTickPath, topTickPaint);
    }

    private void drawChamber(Canvas canvas, int index, boolean active, float drawAngle) {
        boolean spent = spentPrimers[index];
        float press = active ? Math.max(0f, Math.min(1f, topChamberPressProgress)) : 0f;

        canvas.save();
        if (active) {
            float scale = 1f - TOP_CHAMBER_PRESS_DEPTH * press;
            canvas.scale(scale, scale);
            boreFillPaint.setColor(blendColor(COLOR_BORE_FILL, COLOR_ACTIVE_PRESSED_FILL, press));
        } else {
            boreFillPaint.setColor(COLOR_BORE_FILL);
        }

        // Chamfered bore: #09090B recess and crisp #2C2C32 outer ring.
        canvas.drawCircle(0f, 0f, chamberRadius, boreFillPaint);
        canvas.drawCircle(0f, 0f, chamberRadius - boreStrokePaint.getStrokeWidth() * 0.5f,
                boreStrokePaint);

        // Stylized flat cartridge: muted matte brass rim, extractor groove, primer ring.
        if (spent) {
            brassPaint.setColor(COLOR_BRASS_FIRED);
        } else if (active) {
            brassPaint.setColor(COLOR_BRASS_ACTIVE);
        } else {
            brassPaint.setColor(COLOR_BRASS_INACTIVE);
        }
        canvas.drawCircle(0f, 0f, caseRimRadius, brassPaint);
        canvas.drawCircle(0f, 0f, extractorGrooveRadius, extractorGroovePaint);
        canvas.drawCircle(0f, 0f, primerRadius, primerFillPaint);
        canvas.drawCircle(0f, 0f, primerRadius - primerStrokePaint.getStrokeWidth() * 0.5f,
                primerStrokePaint);

        if (!liveMode && spent) {
            // BLIND mode shows the complete physical cartridge head and dark firing-pin dent.
            canvas.drawCircle(0f, 0f, dentRadius, dentPaint);
        }

        if (active) {
            canvas.drawCircle(0f, 0f, activeRingRadius, activeRingPaint);
        }

        if (liveMode) {
            // Counter-rotate around the chamber centre so mode codes stay perfectly upright.
            canvas.save();
            canvas.rotate(RevolverPhysics.uprightLabelRotationDeg(drawAngle));
            FilmStyle style = chamberStyles[index];
            if (style != null) {
                labelPaint.setColor(active ? COLOR_LABEL_LIVE_ACTIVE : COLOR_LABEL_LIVE_INACTIVE);
                labelPaint.setTextSize(labelTextSizeByChamber[index]);
                canvas.drawText(style.getDialLabel(), 0f, labelCenteredBaseline, labelPaint);
                if (spent) {
                    canvas.drawCircle(0f, indicatorDotY, indicatorDotRadius, indicatorDotPaint);
                }
            }
            canvas.restore();
        }
        canvas.restore();
    }

    private static int blendColor(int from, int to, float amount) {
        float t = Math.max(0f, Math.min(1f, amount));
        int a = Math.round(((from >>> 24) & 0xFF) + (((to >>> 24) & 0xFF) - ((from >>> 24) & 0xFF)) * t);
        int r = Math.round(((from >> 16) & 0xFF) + (((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * t);
        int g = Math.round(((from >> 8) & 0xFF) + (((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * t);
        int b = Math.round((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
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
        return hitTestChamberAt(x, y, chamberRadius);
    }

    private int hitTestChamberAt(float x, float y, float hitChamberRadius) {
        return RevolverPhysics.hitTestChamber(
                angleDeg, x - centerX, y - centerY, chamberOrbitRadius, hitChamberRadius);
    }

    private boolean isTopFireTouch(float x, float y) {
        int hit = hitTestChamberAt(x, y, topFireHitRadius);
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
