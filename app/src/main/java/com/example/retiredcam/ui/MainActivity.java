package com.example.retiredcam.ui;

import android.Manifest;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.ImageFormat;
import android.graphics.Paint;
import android.graphics.RenderEffect;
import android.graphics.drawable.ColorDrawable;
import android.hardware.camera2.CameraCharacteristics;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.util.Range;
import android.util.Rational;
import android.util.Size;
import android.util.SizeF;
import android.view.Display;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.OrientationEventListener;
import android.view.Surface;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.annotation.RequiresApi;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraControl;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.CameraState;
import androidx.camera.core.ExposureState;
import androidx.camera.core.FocusMeteringAction;
import androidx.camera.core.FocusMeteringResult;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.MeteringPoint;
import androidx.camera.core.Preview;
import androidx.camera.core.ZoomState;
import androidx.camera.camera2.interop.Camera2CameraInfo;
import androidx.camera.camera2.interop.ExperimentalCamera2Interop;
import androidx.camera.core.resolutionselector.AspectRatioStrategy;
import androidx.camera.core.resolutionselector.ResolutionSelector;
import androidx.camera.core.resolutionselector.ResolutionStrategy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.LiveData;

import com.example.retiredcam.R;
import com.example.retiredcam.audio.SoundHelper;
import com.example.retiredcam.camera.FilmProcessor;
import com.example.retiredcam.camera.GalleryPhoto;
import com.example.retiredcam.camera.MediaStoreSaver;
import com.example.retiredcam.camera.PhotoRepository;
import com.example.retiredcam.camera.RollStore;
import com.example.retiredcam.logic.AutoBurstController;
import com.example.retiredcam.logic.CameraAspectRatio;
import com.example.retiredcam.logic.ChamberManager;
import com.example.retiredcam.logic.DeviceOrientationMapper;
import com.example.retiredcam.logic.FilmColorGrade;
import com.example.retiredcam.logic.FilmStyle;
import com.example.retiredcam.logic.FlashController;
import com.example.retiredcam.logic.FocalLengthMapper;
import com.example.retiredcam.logic.HalfFrameLayout;
import com.example.retiredcam.logic.HalfFrameSession;
import com.example.retiredcam.logic.IdleSleepController;
import com.example.retiredcam.logic.ResolutionPreset;
import com.example.retiredcam.logic.ZoomRestoreState;
import com.google.common.util.concurrent.ListenableFuture;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Retired Camera activity: permissions, CameraX binding, capture flow and UI orchestration.
 */
public class MainActivity extends AppCompatActivity {
    private static final String TAG = "RetiredCam";
    private static final long BADGE_VISIBLE_MS = 700L;
    private static final long BADGE_FADE_OUT_MS = 180L;
    private static final long EV_STEPPER_COLLAPSE_DELAY_MS = 2500L;
    private static final long SCREEN_FLASH_FADE_IN_MS = 60L;
    private static final long SCREEN_FLASH_COMPLETION_DELAY_MS = 120L;
    private static final long SCREEN_FLASH_FADE_OUT_MS = 120L;
    private static final long SCREEN_FLASH_MIN_TIMEOUT_MS = 800L;
    private static final long SCREEN_FLASH_MAX_TIMEOUT_MS = 3000L;
    private static final long ORIENTATION_ANIMATION_MS = 180L;
    private static final long ZOOM_ANIMATION_DURATION_MS = 160L;
    private static final float PREFERRED_REFRESH_RATE_HZ = 60f;
    private static final float FALLBACK_MIN_ZOOM_RATIO = 1f;
    private static final float FALLBACK_MAX_ZOOM_RATIO = 100f;
    private static final int MAX_PENDING_CAPTURE_JOBS = 24;
    private static final String STATE_PREFS = ResolutionPreset.PREFS_NAME;
    private static final String KEY_FRAME_COUNTER = "frame_counter";
    private static final String KEY_ROLL_MODE = "roll_mode";
    private static final String KEY_DRUM_LOCKED = "drum_locked";
    private static final String KEY_HAS_FIRED_SHOT = "has_fired_shot";
    private static final String KEY_HAS_SEEN_GUIDE = "has_seen_guide";
    private static final String KEY_GUIDE_REOPEN_PENDING = "guide_reopen_pending";
    private static final String KEY_ASPECT_RATIO = "aspect_ratio";
    private static final String KEY_ZOOM_TARGET_FOCAL_MM = "zoom_target_focal_mm";
    private static final String STATE_ZOOM_TARGET_FOCAL_MM = "state_zoom_target_focal_mm";
    private static final float HERO_VISIBLE_FRACTION = 0.55f;
    private static final float HERO_BOTTOM_INSET_CLEARANCE_DP = 14f;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final IdleSleepController idleSleepController = new IdleSleepController();
    private final Runnable idleSleepRunnable = this::enterIdleSleepIfAllowed;
    private final Random random = new Random();
    private final ChamberManager chamberManager = new ChamberManager();

    private View rootView;
    private View sleepOverlay;
    private View halfFrameChip;
    private ImageView halfFramePreview;
    private Bitmap halfFrameThumbnail;
    private PreviewView previewView;
    private View shutterFlash;
    private View screenFlashOverlay;
    private FrontFillBorderView frontFillBorder;
    private TextView styleBadge;
    private View permissionPanel;
    private TextView permissionAction;
    private ImageButton flashButton;
    private ImageButton lensButton;
    private ImageButton helpButton;
    private View thumbnailContainer;
    private ImageView thumbnailButton;
    private TextView hudResolution;
    private TextView hudAspectRatio;
    private TextView hudFrameCounter;
    private TextView hudExposure;
    private TextView hudZoom;
    private TextView firePromptText;
    private TextView fireArrow;
    private View evStepper;
    private TextView evStepMinus;
    private TextView evStepPlus;
    private TextView modeToggleButton;
    private TextView developButton;
    private TextView rollCounterBadge;
    private TextView autoModeLabel;
    private TextView lockModeLabel;
    private View drumModeToggle;
    private PreviewVignetteView previewVignette;
    private AspectMaskView aspectMaskView;
    private FocusReticleView focusReticleView;
    private RevolverCylinderView revolverView;

    private final Paint previewFilterPaint = new Paint();
    private final Runnable evStepperCollapseRunnable = this::hideEvStepper;
    private final ColorFilter[] previewFilters = new ColorFilter[FilmStyle.values().length];
    private PreviewRenderEffectCache previewRenderEffectCache;
    private final AutoBurstController autoBurstController = new AutoBurstController();
    private final HalfFrameSession halfFrameSession = new HalfFrameSession();
    private final DeviceOrientationMapper orientationMapper = new DeviceOrientationMapper();
    private final AtomicInteger pendingCaptureJobs = new AtomicInteger();
    private final FlashController flashController = new FlashController();
    private final ImageCapture.ScreenFlash screenFlash = new ImageCapture.ScreenFlash() {
        @Override
        public void apply(long expirationTimeMillis,
                          @NonNull ImageCapture.ScreenFlashListener listener) {
            runOnUiThread(() -> applyScreenFlashUi(expirationTimeMillis, listener));
        }

        @Override
        public void clear() {
            runOnUiThread(MainActivity.this::clearScreenFlashUi);
        }
    };
    private boolean screenFlashPulseActive;
    private Runnable pendingScreenFlashComplete;
    private Runnable pendingScreenFlashSafety;
    private JpegFrame pendingBurstFirstFrame;
    private CaptureRequest pendingBurstRequest;
    private Runnable pendingBurstSecondRunnable;
    private ObjectAnimator firePromptPulseAnimator;

    private SharedPreferences statePrefs;
    private RollStore rollStore;
    private int frameCounter;
    private int rollCount;
    private boolean rollMode;
    private boolean drumLocked;
    private boolean hasFiredShot;
    private int heroBottomInsetPx;
    private boolean rollExportInProgress;
    private SoundHelper soundHelper;
    private FilmProcessor filmProcessor;
    private ThreadPoolExecutor processingExecutor;
    private ActivityResultLauncher<String> cameraPermissionLauncher;

    private ProcessCameraProvider cameraProvider;
    private ImageCapture imageCapture;
    private Camera activeCamera;
    private CameraControl cameraControl;
    private LiveData<ZoomState> zoomStateLiveData;
    private ZoomState zoomState;
    private LiveData<CameraState> cameraStateLiveData;
    private boolean cameraBound;
    private boolean cameraBindingInProgress;
    private int lensFacing = CameraSelector.LENS_FACING_BACK;
    private boolean hasFlashUnit;
    private boolean exposureSupported;
    private Range<Integer> exposureRange;
    private float exposureStep;
    private int exposureIndex;
    private float nativeEquivalentFocalMm = FocalLengthMapper.FALLBACK_NATIVE_EQUIVALENT_MM;
    private int currentFocalLengthMm = Math.round(FocalLengthMapper.FALLBACK_NATIVE_EQUIVALENT_MM);
    private int currentTargetFocalMm = Math.round(FocalLengthMapper.FALLBACK_NATIVE_EQUIVALENT_MM);
    private int rearTargetFocalMm = Math.round(FocalLengthMapper.FALLBACK_NATIVE_EQUIVALENT_MM);
    private float currentZoomRatio = 1.0f;
    private ValueAnimator zoomAnimator;
    private int zoomAnimationGeneration;
    private boolean isCapturing;
    private boolean inFlightCapture;
    private int captureGeneration;
    private int appliedSnappedOrientation = DeviceOrientationMapper.PORTRAIT;
    private OrientationEventListener orientationListener;
    private boolean permissionRequestedThisSession;
    private boolean permissionPanelVisible;
    private boolean activityResumed;
    private boolean swallowingWakeGesture;
    private boolean guidePausedCamera;

    private Bitmap thumbnailBitmap;
    private int galleryThumbnailRefreshGeneration;
    private ActivityResultLauncher<Intent> galleryLauncher;
    private int badgeToken;
    private Runnable pendingBadgeHide;

    private ResolutionPreset resolutionPreset = ResolutionPreset.P480;
    private CameraAspectRatio aspectRatio = CameraAspectRatio.RATIO_4_3;
    private Dialog guideDialog;
    private boolean deferCameraUntilGuideDismissed;
    private boolean switchingGuideLanguage;

    @Override
    protected void attachBaseContext(Context newBase) {
        LocaleManager.applySavedLocale(newBase);
        super.attachBaseContext(newBase);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LocaleManager.applySavedLocale(this);
        EdgeToEdge.enable(this);
        WindowManager.LayoutParams windowAttributes = getWindow().getAttributes();
        windowAttributes.preferredRefreshRate = PREFERRED_REFRESH_RATE_HZ;
        getWindow().setAttributes(windowAttributes);
        setContentView(R.layout.activity_main);

        bindViews();
        applySystemBarInsets();
        configureViews();
        statePrefs = getSharedPreferences(STATE_PREFS, MODE_PRIVATE);
        rollStore = new RollStore(this);
        frameCounter = statePrefs.getInt(KEY_FRAME_COUNTER, 0);
        hasFiredShot = statePrefs.getBoolean(KEY_HAS_FIRED_SHOT, frameCounter > 0);
        rollMode = statePrefs.getBoolean(KEY_ROLL_MODE, false);
        drumLocked = statePrefs.getBoolean(KEY_DRUM_LOCKED, false);
        rollCount = rollStore.count();
        resolutionPreset = ResolutionPreset.fromStoredName(
                statePrefs.getString(ResolutionPreset.PREF_KEY, null));
        aspectRatio = CameraAspectRatio.fromStoredName(
                statePrefs.getString(KEY_ASPECT_RATIO, null));
        int savedRearTarget = statePrefs.getInt(KEY_ZOOM_TARGET_FOCAL_MM,
                Math.round(FocalLengthMapper.FALLBACK_NATIVE_EQUIVALENT_MM));
        if (savedInstanceState != null
                && savedInstanceState.containsKey(STATE_ZOOM_TARGET_FOCAL_MM)) {
            savedRearTarget = savedInstanceState.getInt(
                    STATE_ZOOM_TARGET_FOCAL_MM, savedRearTarget);
        }
        rearTargetFocalMm = ZoomRestoreState.sanitizeRearTarget(
                savedRearTarget, FocalLengthMapper.FALLBACK_NATIVE_EQUIVALENT_MM);
        currentTargetFocalMm = rearTargetFocalMm;
        updateResolutionUi();
        updateAspectRatioUi();
        updateFrameHud();
        updateExposureUi();
        updateZoomUi();
        updateModeUi();
        updateDrumModeUi();
        updateFirePrompt();
        soundHelper = new SoundHelper();
        // v2.6 double exposure is session-only; remove any orphaned legacy disk cache first.
        FilmProcessor.deleteLegacyCache(getCacheDir());
        filmProcessor = new FilmProcessor();
        processingExecutor = new ThreadPoolExecutor(
                2, 2, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(MAX_PENDING_CAPTURE_JOBS),
                runnable -> {
                    Thread thread = new Thread(runnable, "RetiredCam-Process");
                    thread.setDaemon(true);
                    thread.setPriority(Thread.NORM_PRIORITY - 1);
                    return thread;
                });
        updateLivePreview();

        cameraPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    permissionRequestedThisSession = true;
                    if (granted) {
                        showPermissionPanel(false);
                        startCamera();
                    } else if (!isDestroyed()) {
                        showPermissionPanel(true);
                    }
                });
        galleryLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getData() != null && result.getData().getBooleanExtra(
                            GalleryActivity.EXTRA_LATEST_PHOTO_DELETED, false)) {
                        refreshLatestGalleryThumbnail();
                    }
                });

        updateFlashUi();
        updateFrontFlashAimingState();
        updateLensUi();
        updateShutterEnabled();

        boolean reopenGuide = statePrefs.getBoolean(KEY_GUIDE_REOPEN_PENDING, false);
        if (reopenGuide) {
            statePrefs.edit().putBoolean(KEY_GUIDE_REOPEN_PENDING, false).apply();
        }
        boolean hasSeenGuide = statePrefs.getBoolean(KEY_HAS_SEEN_GUIDE, false);
        if (!hasSeenGuide || reopenGuide) {
            showGuideDialog(true);
        } else {
            startCameraOrRequestPermission();
        }
    }

    private void startCameraOrRequestPermission() {
        if (hasCameraPermission()) {
            showPermissionPanel(false);
            startCamera();
        } else {
            showPermissionPanel(true);
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        activityResumed = true;
        boolean sleeping = idleSleepController.isAsleep();
        boolean guideShowing = isGuideDialogShowing();
        if (!sleeping && !guideShowing && !deferCameraUntilGuideDismissed) {
            if (hasCameraPermission()) {
                showPermissionPanel(false);
                if (!cameraBound && !cameraBindingInProgress) {
                    startCamera();
                }
            } else if (permissionRequestedThisSession) {
                showPermissionPanel(true);
            }
        }
        if (rollStore != null) {
            rollCount = rollStore.count();
            updateModeUi();
        }
        if (!sleeping && !guideShowing) {
            if (orientationListener != null) {
                orientationListener.enable();
            }
            if (activeCamera != null && cameraControl != null) {
                applyCurrentZoomImmediate();
            }
            updateShutterEnabled();
            updateFrontFlashAimingState();
            scheduleIdleSleep();
        } else {
            updateShutterEnabled();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        activityResumed = false;
        swallowingWakeGesture = false;
        mainHandler.removeCallbacks(idleSleepRunnable);
        cancelZoomAnimation();
        if (orientationListener != null) {
            orientationListener.disable();
        }
        hideEvStepper();
        cancelPendingAutoBurst();
        if (soundHelper != null) {
            soundHelper.stopAll();
        }
        releaseScreenFlashForBackground();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (idleSleepController.isAsleep() || swallowingWakeGesture) {
            if (action == MotionEvent.ACTION_DOWN && idleSleepController.isAsleep()) {
                swallowingWakeGesture = true;
                wakeFromIdleSleep();
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                swallowingWakeGesture = false;
            }
            return true;
        }
        if (action == MotionEvent.ACTION_DOWN) {
            scheduleIdleSleep();
        }
        return super.dispatchTouchEvent(event);
    }

    private boolean isGuideDialogShowing() {
        return guideDialog != null && guideDialog.isShowing();
    }

    private void syncIdleSleepFlags() {
        idleSleepController.setBurstInProgress(autoBurstController.isBurstInProgress());
        idleSleepController.setScreenFlashActive(screenFlashPulseActive);
        idleSleepController.setPermissionPanelVisible(permissionPanelVisible);
        idleSleepController.setGuideDialogVisible(isGuideDialogShowing());
    }

    private void scheduleIdleSleep() {
        mainHandler.removeCallbacks(idleSleepRunnable);
        if (!activityResumed || idleSleepController.isAsleep()) {
            return;
        }
        syncIdleSleepFlags();
        if (idleSleepController.shouldScheduleTimeout()) {
            mainHandler.postDelayed(idleSleepRunnable, IdleSleepController.IDLE_TIMEOUT_MS);
        }
    }

    private void enterIdleSleepIfAllowed() {
        if (!activityResumed || isFinishing() || isDestroyed()) {
            return;
        }
        syncIdleSleepFlags();
        if (!idleSleepController.markAsleep()) {
            return;
        }
        enterIdleSleep();
    }

    private void enterIdleSleep() {
        swallowingWakeGesture = false;
        cancelZoomAnimation();
        hideEvStepper();
        cancelPendingAutoBurst();
        if (orientationListener != null) {
            orientationListener.disable();
        }
        if (soundHelper != null) {
            soundHelper.stopAll();
        }
        releaseScreenFlashForBackground();
        if (cameraProvider != null) {
            try {
                cameraProvider.unbindAll();
            } catch (RuntimeException error) {
                Log.w(TAG, "Camera unbind failed during idle sleep", error);
            }
        }
        clearCameraReferences();
        updateFlashUi();
        updateExposureUi();
        updateZoomUi();
        updateShutterEnabled();
        if (sleepOverlay != null) {
            sleepOverlay.setVisibility(View.VISIBLE);
        }
    }

    private void wakeFromIdleSleep() {
        if (!idleSleepController.isAsleep()) {
            return;
        }
        idleSleepController.wake();
        if (sleepOverlay != null) {
            sleepOverlay.setVisibility(View.GONE);
        }
        if (!activityResumed || isFinishing() || isDestroyed()) {
            return;
        }
        if (orientationListener != null) {
            orientationListener.enable();
        }
        if (cameraProvider != null) {
            bindCameraUseCases();
        } else if (!deferCameraUntilGuideDismissed && !isGuideDialogShowing()) {
            startCameraOrRequestPermission();
        }
        scheduleIdleSleep();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_ZOOM_TARGET_FOCAL_MM, rearTargetFocalMm);
    }

    @Override
    protected void onStop() {
        super.onStop();
        releaseScreenFlashForBackground();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int keyCode = event.getKeyCode();
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                if (idleSleepController.isAsleep()) {
                    wakeFromIdleSleep();
                } else {
                    scheduleIdleSleep();
                    onShutterPressed();
                }
            }
            // Consume both down and up (including repeats) so hardware shutter keys never change volume.
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private void bindViews() {
        rootView = findViewById(R.id.root);
        sleepOverlay = findViewById(R.id.sleepOverlay);
        sleepOverlay.setOnClickListener(v -> wakeFromIdleSleep());
        previewView = findViewById(R.id.previewView);
        shutterFlash = findViewById(R.id.shutterFlash);
        screenFlashOverlay = findViewById(R.id.screenFlashOverlay);
        frontFillBorder = findViewById(R.id.frontFillBorder);
        styleBadge = findViewById(R.id.styleBadge);
        permissionPanel = findViewById(R.id.permissionPanel);
        permissionAction = findViewById(R.id.permissionAction);
        flashButton = findViewById(R.id.flashButton);
        lensButton = findViewById(R.id.lensButton);
        helpButton = findViewById(R.id.helpButton);
        thumbnailButton = findViewById(R.id.thumbnailButton);
        hudResolution = findViewById(R.id.hudResolution);
        hudAspectRatio = findViewById(R.id.hudAspectRatio);
        previewVignette = findViewById(R.id.previewVignette);
        aspectMaskView = findViewById(R.id.aspectMaskView);
        halfFrameChip = findViewById(R.id.halfFrameChip);
        halfFramePreview = findViewById(R.id.halfFramePreview);
        TextView halfFrameCancel = findViewById(R.id.halfFrameCancel);
        halfFrameCancel.setOnClickListener(v -> cancelHalfFrame(true));
        drumModeToggle = findViewById(R.id.drumModeToggle);
        autoModeLabel = findViewById(R.id.autoModeLabel);
        lockModeLabel = findViewById(R.id.lockModeLabel);
        hudFrameCounter = findViewById(R.id.hudFrameCounter);
        hudExposure = findViewById(R.id.hudExposure);
        hudZoom = findViewById(R.id.hudZoom);
        evStepper = findViewById(R.id.evStepper);
        evStepMinus = findViewById(R.id.evStepMinus);
        evStepPlus = findViewById(R.id.evStepPlus);
        firePromptText = findViewById(R.id.firePromptText);
        fireArrow = findViewById(R.id.fireArrow);
        modeToggleButton = findViewById(R.id.modeToggleButton);
        developButton = findViewById(R.id.developButton);
        rollCounterBadge = findViewById(R.id.rollCounterBadge);
        thumbnailContainer = findViewById(R.id.thumbnailContainer);
        thumbnailContainer.setClipToOutline(true);
        focusReticleView = findViewById(R.id.focusReticleView);
        revolverView = findViewById(R.id.revolverView);
    }

    private void applySystemBarInsets() {
        final int bottomClearancePx = Math.round(HERO_BOTTOM_INSET_CLEARANCE_DP
                * getResources().getDisplayMetrics().density);
        ViewCompat.setOnApplyWindowInsetsListener(rootView, (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, 0);
            heroBottomInsetPx = bars.bottom + bottomClearancePx;
            updateHeroCylinderLayout(revolverView.getWidth());
            return windowInsets;
        });
    }

    private void configureViews() {
        previewView.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        previewView.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);

        flashButton.setOnClickListener(v -> cycleFlashMode());
        lensButton.setOnClickListener(v -> toggleLens());
        helpButton.setOnClickListener(v -> showGuideDialog(false));
        hudResolution.setOnClickListener(v -> cycleResolutionPreset());
        hudAspectRatio.setOnClickListener(v -> cycleAspectRatio());
        thumbnailButton.setOnClickListener(v -> openGallery());
        orientationListener = new OrientationEventListener(this) {
            @Override
            public void onOrientationChanged(int orientation) {
                if (orientation == ORIENTATION_UNKNOWN) {
                    return;
                }
                int snapped = orientationMapper.onOrientationChanged(orientation);
                if (snapped != appliedSnappedOrientation) {
                    applyDeviceOrientation(snapped);
                }
            }
        };
        permissionAction.setOnClickListener(v -> onPermissionActionClicked());
        hudExposure.setOnClickListener(v -> toggleEvStepper());
        hudZoom.setOnClickListener(v -> cycleZoom());
        evStepMinus.setOnClickListener(v -> adjustExposure(-1));
        evStepPlus.setOnClickListener(v -> adjustExposure(1));
        focusReticleView.setOnFocusTapListener(this::handleTapToFocus);
        modeToggleButton.setOnClickListener(v -> toggleShootingMode());
        developButton.setOnClickListener(v -> developRoll(false));
        drumModeToggle.setOnClickListener(v -> toggleDrumMode());

        revolverView.setChamberStyles(chamberManager.getChambers());
        configureHeroCylinderLayout();

        revolverView.setOnCylinderListener(new RevolverCylinderView.OnCylinderListener() {
            @Override
            public void onTick() {
                soundHelper.playTick();
            }

            @Override
            public void onChamberSelected(int chamberIndex) {
                cancelPendingAutoBurst();
                chamberManager.setChamber(chamberIndex);
                updateLivePreview();
                updateFirePrompt();
            }

            @Override
            public void onReloadRequested() {
                requestReload();
            }

            @Override
            public void onShutterPressed() {
                MainActivity.this.onShutterPressed();
            }

            @Override
            public void onCylinderInteractionStarted() {
                // Immediate cancellation on the first drag/tap toward another chamber.
                cancelPendingAutoBurst();
            }
        });
    }

    /**
     * Counter-rotates the floating controls and drum hit-test labels while keeping the top bar,
     * hero header and previewFrame physically locked to the portrait window. Capture target
     * rotation follows the snapped device orientation so landscape photos save upright.
     */
    private void applyDeviceOrientation(int snappedAngle) {
        appliedSnappedOrientation = snappedAngle;
        hideEvStepper();
        float uiRotation = DeviceOrientationMapper.uiRotationForSnappedAngle(snappedAngle);
        animateControlRotation(flashButton, uiRotation);
        animateControlRotation(helpButton, uiRotation);
        animateControlRotation(thumbnailContainer, uiRotation);
        animateControlRotation(lensButton, uiRotation);
        animateControlRotation(hudExposure, uiRotation);
        animateControlRotation(hudZoom, uiRotation);
        animateControlRotation(styleBadge, uiRotation);
        if (revolverView != null) {
            revolverView.setDeviceRotationDeg(uiRotation);
        }
        if (imageCapture != null) {
            imageCapture.setTargetRotation(
                    DeviceOrientationMapper.surfaceRotationForSnappedAngle(snappedAngle));
        }
    }

    private static void animateControlRotation(View view, float rotationDeg) {
        if (view == null) {
            return;
        }
        view.animate().rotation(rotationDeg).setDuration(ORIENTATION_ANIMATION_MS).start();
    }

    private void configureHeroCylinderLayout() {
        revolverView.addOnLayoutChangeListener((view, left, top, right, bottom,
                                                 oldLeft, oldTop, oldRight, oldBottom) ->
                updateHeroCylinderLayout(right - left));
    }

    private void updateHeroCylinderLayout(int width) {
        if (width <= 0 || revolverView == null) {
            return;
        }
        ConstraintLayout.LayoutParams revolverParams =
                (ConstraintLayout.LayoutParams) revolverView.getLayoutParams();
        if (revolverParams.bottomMargin != heroBottomInsetPx) {
            revolverParams.bottomMargin = heroBottomInsetPx;
            revolverView.setLayoutParams(revolverParams);
        }
        float translationY = width * (1f - HERO_VISIBLE_FRACTION);
        if (Math.abs(revolverView.getTranslationY() - translationY) > 0.5f) {
            revolverView.setTranslationY(translationY);
        }
        View heroGuide = findViewById(R.id.heroGuide);
        if (heroGuide == null) {
            return;
        }
        int guideEnd = Math.round(width * HERO_VISIBLE_FRACTION) + heroBottomInsetPx;
        ConstraintLayout.LayoutParams guideParams =
                (ConstraintLayout.LayoutParams) heroGuide.getLayoutParams();
        if (guideParams.guideEnd != guideEnd) {
            guideParams.guideEnd = guideEnd;
            heroGuide.setLayoutParams(guideParams);
        }
    }

    private void toggleDrumMode() {
        drumLocked = !drumLocked;
        statePrefs.edit().putBoolean(KEY_DRUM_LOCKED, drumLocked).apply();
        updateDrumModeUi();
        if (soundHelper != null) {
            soundHelper.playTick();
        }
        drumModeToggle.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
    }

    private void updateDrumModeUi() {
        int activeColor = getColor(R.color.fg);
        int inactiveColor = getColor(R.color.mode_inactive);
        autoModeLabel.setTextColor(drumLocked ? inactiveColor : activeColor);
        lockModeLabel.setTextColor(drumLocked ? activeColor : inactiveColor);
        autoModeLabel.setBackgroundResource(drumLocked ? 0 : R.drawable.bg_segment_active);
        lockModeLabel.setBackgroundResource(drumLocked ? R.drawable.bg_segment_active : 0);
        autoModeLabel.setSelected(!drumLocked);
        lockModeLabel.setSelected(drumLocked);
    }

    private void updateResolutionUi() {
        if (hudResolution == null) {
            return;
        }
        hudResolution.setText(resolutionPreset.getLabel());
    }

    private void updateAspectRatioUi() {
        if (hudAspectRatio == null) {
            return;
        }
        hudAspectRatio.setText(aspectRatio.getLabel());
    }

    private void cycleAspectRatio() {
        if (isCapturing || cameraBindingInProgress || rollExportInProgress) {
            return;
        }
        cancelPendingAutoBurst();
        if (aspectRatio == CameraAspectRatio.HALF_FRAME
                && halfFrameSession.hasFirstHalf()) {
            cancelHalfFrame(true);
        }
        aspectRatio = aspectRatio.next();
        statePrefs.edit().putString(KEY_ASPECT_RATIO, aspectRatio.name()).apply();
        updateAspectRatioUi();
        if (aspectMaskView != null) {
            aspectMaskView.setAspectRatio(aspectRatio);
        }
        if (soundHelper != null) {
            soundHelper.playTick();
        }
        hudAspectRatio.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
    }

    private void cycleResolutionPreset() {
        if (isCapturing || cameraBindingInProgress || rollExportInProgress) {
            return;
        }
        cancelPendingAutoBurst();
        resolutionPreset = resolutionPreset.next();
        statePrefs.edit().putString(ResolutionPreset.PREF_KEY, resolutionPreset.name()).apply();
        updateResolutionUi();
        if (soundHelper != null) {
            soundHelper.playTick();
        }
        hudResolution.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        if (cameraProvider != null && cameraBound) {
            bindCameraUseCases();
        }
    }

    private void showGuideDialog(boolean deferCamera) {
        if (guideDialog != null && guideDialog.isShowing()) {
            return;
        }
        if (deferCamera) {
            deferCameraUntilGuideDismissed = true;
        }
        if (statePrefs != null) {
            statePrefs.edit().putBoolean(KEY_HAS_SEEN_GUIDE, true).apply();
        }
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        View content = getLayoutInflater().inflate(
                R.layout.dialog_guide, new FrameLayout(this), false);
        dialog.setContentView(content);
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);

        final View languageToggle = content.findViewById(R.id.guideLanguageToggle);
        final TextView langEn = content.findViewById(R.id.guideLangEn);
        final TextView langRu = content.findViewById(R.id.guideLangRu);
        final TextView dismiss = content.findViewById(R.id.guideDismissButton);
        updateGuideLanguageUi(langEn, langRu);

        languageToggle.setOnClickListener(v -> {
            if (switchingGuideLanguage) {
                return;
            }
            switchingGuideLanguage = true;
            String current = LocaleManager.currentLanguage(MainActivity.this);
            String next = LocaleManager.LANG_RU.equals(current)
                    ? LocaleManager.LANG_EN : LocaleManager.LANG_RU;
            if (statePrefs != null) {
                statePrefs.edit().putBoolean(KEY_GUIDE_REOPEN_PENDING, true).apply();
            }
            LocaleManager.setLanguage(MainActivity.this, next);
        });
        dismiss.setOnClickListener(v -> dialog.dismiss());
        dialog.setOnDismissListener(d -> {
            if (guideDialog == dialog) {
                guideDialog = null;
            }
            if (switchingGuideLanguage || isFinishing() || isDestroyed()) {
                return;
            }
            boolean shouldRestartCamera = deferCameraUntilGuideDismissed || guidePausedCamera;
            deferCameraUntilGuideDismissed = false;
            guidePausedCamera = false;
            if (!activityResumed || idleSleepController.isAsleep()) {
                return;
            }
            if (orientationListener != null) {
                orientationListener.enable();
            }
            if (shouldRestartCamera) {
                startCameraOrRequestPermission();
            } else {
                updateShutterEnabled();
                scheduleIdleSleep();
            }
        });

        guideDialog = dialog;
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(0.78f);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT);
        }
        pauseForGuideDialog();
    }

    private void pauseForGuideDialog() {
        mainHandler.removeCallbacks(idleSleepRunnable);
        if (orientationListener != null) {
            orientationListener.disable();
        }
        if (isCapturing || inFlightCapture || autoBurstController.isBurstInProgress()) {
            return;
        }
        cancelZoomAnimation();
        hideEvStepper();
        if (soundHelper != null) {
            soundHelper.stopAll();
        }
        releaseScreenFlashForBackground();
        guidePausedCamera = false;
        if (cameraProvider == null || !cameraBound) {
            return;
        }
        guidePausedCamera = true;
        try {
            cameraProvider.unbindAll();
        } catch (RuntimeException error) {
            Log.w(TAG, "Camera unbind failed while guide is open", error);
        }
        clearCameraReferences();
        updateFlashUi();
        updateExposureUi();
        updateZoomUi();
        updateShutterEnabled();
    }

    private void updateGuideLanguageUi(TextView langEn, TextView langRu) {
        boolean russian = LocaleManager.LANG_RU.equals(LocaleManager.currentLanguage(this));
        langEn.setTextColor(getColor(russian ? R.color.mode_inactive : R.color.fg));
        langRu.setTextColor(getColor(russian ? R.color.fg : R.color.mode_inactive));
        langEn.setBackgroundResource(russian ? 0 : R.drawable.bg_segment_active);
        langRu.setBackgroundResource(russian ? R.drawable.bg_segment_active : 0);
        langEn.setSelected(!russian);
        langRu.setSelected(russian);
    }

    private void updateLivePreview() {
        if (previewView == null) {
            return;
        }
        FilmStyle style = chamberManager.getCurrentStyle();
        if (frontFillBorder != null) {
            frontFillBorder.setFlashTintColor(currentScreenFlashTint());
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (previewRenderEffectCache == null) {
                previewRenderEffectCache = new PreviewRenderEffectCache();
            }
            previewView.setLayerType(View.LAYER_TYPE_NONE, null);
            previewView.setRenderEffect(
                    previewRenderEffectCache.effectFor(style, previewFilterFor(style)));
        } else {
            previewFilterPaint.setColorFilter(previewFilterFor(style));
            previewView.setLayerType(View.LAYER_TYPE_HARDWARE, previewFilterPaint);
        }
        previewVignette.setVisibility(View.VISIBLE);
        previewVignette.setAlpha(vignetteAlphaFor(style));
        if (aspectMaskView != null) {
            aspectMaskView.setAspectRatio(aspectRatio);
        }
    }

    private ColorFilter previewFilterFor(FilmStyle style) {
        int index = style.ordinal();
        if (previewFilters[index] != null) {
            return previewFilters[index];
        }
        ColorFilter filter = new ColorMatrixColorFilter(
                new ColorMatrix(FilmColorGrade.previewMatrix(style)));
        previewFilters[index] = filter;
        return filter;
    }

    private static float vignetteAlphaFor(FilmStyle style) {
        switch (style) {
            case EXP_98:
                return 0.62f;
            case CONTAX_T2:
                return 0.42f;
            case POLAROID_SX70:
                return 0.58f;
            case CINE_800T:
                return 0.68f;
            case CCD_2005:
                return 0.32f;
            case HOLGA_2X:
            default:
                return 1.0f;
        }
    }

    private void updateFirePrompt() {
        if (firePromptText == null || fireArrow == null) {
            return;
        }
        if (autoBurstController.isBurstInProgress()) {
            firePromptText.setTextColor(getColor(R.color.fg));
            firePromptText.setText(R.string.fire_prompt_auto_double);
            fireArrow.setVisibility(View.GONE);
            startDoubleExposureFirePromptPulse();
            return;
        }
        stopDoubleExposureFirePromptPulse();
        if (halfFrameSession.hasFirstHalf()) {
            firePromptText.setTextColor(getColor(R.color.accent));
            firePromptText.setText(R.string.fire_prompt_half_frame);
            fireArrow.setVisibility(View.GONE);
            return;
        }
        firePromptText.setTextColor(getColor(R.color.fg));
        if (!hasFiredShot) {
            firePromptText.setText(R.string.fire_prompt);
            fireArrow.setVisibility(View.VISIBLE);
            return;
        }
        fireArrow.setVisibility(View.GONE);
        FilmStyle style = chamberManager.getCurrentStyle();
        firePromptText.setText(style.getHudName());
    }

    private void startDoubleExposureFirePromptPulse() {
        if (firePromptPulseAnimator != null) {
            return;
        }
        firePromptPulseAnimator = ObjectAnimator.ofFloat(firePromptText, View.ALPHA, 1f, 0.58f);
        firePromptPulseAnimator.setDuration(520L);
        firePromptPulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
        firePromptPulseAnimator.setRepeatMode(ValueAnimator.REVERSE);
        firePromptPulseAnimator.setInterpolator(new AccelerateDecelerateInterpolator());
        firePromptPulseAnimator.start();
    }

    private void stopDoubleExposureFirePromptPulse() {
        if (firePromptPulseAnimator != null) {
            firePromptPulseAnimator.cancel();
            firePromptPulseAnimator = null;
        }
        if (firePromptText != null) {
            firePromptText.setAlpha(1f);
        }
    }

    /**
     * Cancels the pending 650ms HOLGA 2x second frame and discards any already captured first JPEG.
     */
    private void cancelPendingAutoBurst() {
        boolean active = autoBurstController.isBurstInProgress();
        if (!active && pendingBurstSecondRunnable == null
                && pendingBurstFirstFrame == null && pendingBurstRequest == null) {
            return;
        }
        if (pendingBurstSecondRunnable != null) {
            mainHandler.removeCallbacks(pendingBurstSecondRunnable);
            pendingBurstSecondRunnable = null;
        }
        pendingBurstFirstFrame = null;
        CaptureRequest request = pendingBurstRequest;
        pendingBurstRequest = null;
        if (active) {
            autoBurstController.cancel();
        }
        if (request != null) {
            releaseCaptureLock(request.captureToken);
        }
        updateFirePrompt();
    }

    private static void recycleBitmap(Bitmap bitmap) {
        if (bitmap != null && !bitmap.isRecycled()) {
            bitmap.recycle();
        }
    }

    private boolean hasCameraPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void showPermissionPanel(boolean show) {
        permissionPanelVisible = show;
        permissionPanel.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) {
            mainHandler.removeCallbacks(idleSleepRunnable);
            focusReticleView.clear();
            boolean openSettings = permissionRequestedThisSession
                    && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA);
            permissionAction.setText(openSettings
                    ? R.string.permission_open_settings
                    : R.string.permission_retry);
        } else {
            scheduleIdleSleep();
        }
        updateShutterEnabled();
    }

    private void onPermissionActionClicked() {
        if (hasCameraPermission()) {
            showPermissionPanel(false);
            startCamera();
            return;
        }
        boolean openSettings = permissionRequestedThisSession
                && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA);
        if (openSettings) {
            openAppSettings();
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    private void openAppSettings() {
        Intent intent = new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", getPackageName(), null));
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException error) {
            Toast.makeText(this, R.string.camera_bind_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void startCamera() {
        if (!hasCameraPermission()) {
            showPermissionPanel(true);
            return;
        }
        if (cameraBindingInProgress) {
            return;
        }
        cameraBindingInProgress = true;
        final ListenableFuture<ProcessCameraProvider> providerFuture = ProcessCameraProvider.getInstance(this);
        providerFuture.addListener(() -> {
            if (isDestroyed() || idleSleepController.isAsleep()) {
                cameraBindingInProgress = false;
                return;
            }
            try {
                cameraProvider = providerFuture.get();
                bindCameraUseCases();
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                cameraBindingInProgress = false;
                Log.e(TAG, "Camera provider initialization interrupted", error);
                onCameraUnavailable();
            } catch (Exception error) {
                cameraBindingInProgress = false;
                Log.e(TAG, "Camera provider initialization failed", error);
                onCameraUnavailable();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void bindCameraUseCases() {
        if (cameraProvider == null || isDestroyed()) {
            cameraBindingInProgress = false;
            return;
        }
        ResolutionSelector previewSelector = createPreviewResolutionSelector();
        ResolutionSelector captureSelector = createResolutionSelector(resolutionPreset);
        int previewRotation = currentDisplayRotation();
        int captureRotation = DeviceOrientationMapper.surfaceRotationForSnappedAngle(
                orientationMapper.getSnappedAngle());

        cameraProvider.unbindAll();
        clearCameraReferences();

        boolean bound = tryBindUseCases(
                lensFacing, previewSelector, captureSelector, previewRotation, captureRotation);
        if (!bound && lensFacing == CameraSelector.LENS_FACING_FRONT) {
            Toast.makeText(this, R.string.front_camera_unavailable, Toast.LENGTH_SHORT).show();
            lensFacing = CameraSelector.LENS_FACING_BACK;
            updateLensUi();
            bound = tryBindUseCases(
                    lensFacing, previewSelector, captureSelector, previewRotation, captureRotation);
        }

        cameraBindingInProgress = false;
        if (bound) {
            showPermissionPanel(false);
            focusReticleView.clear();
            updateFlashUi();
            updateFrontFlashAimingState();
            updateLensUi();
            updateExposureUi();
            updateZoomUi();
            applyCurrentZoomImmediate();
        } else {
            clearCameraReferences();
            updateFlashUi();
            updateFrontFlashAimingState();
            updateExposureUi();
            updateZoomUi();
            onCameraUnavailable();
        }
        updateShutterEnabled();
    }

    private void clearCameraReferences() {
        hideEvStepper();
        cancelZoomAnimation();
        if (zoomStateLiveData != null) {
            zoomStateLiveData.removeObservers(this);
            zoomStateLiveData = null;
        }
        if (cameraStateLiveData != null) {
            cameraStateLiveData.removeObservers(this);
            cameraStateLiveData = null;
        }
        zoomState = null;
        activeCamera = null;
        cameraControl = null;
        cameraBound = false;
        imageCapture = null;
        inFlightCapture = false;
        hasFlashUnit = false;
        exposureSupported = false;
        exposureRange = null;
        exposureStep = 0f;
        exposureIndex = 0;
        nativeEquivalentFocalMm = FocalLengthMapper.FALLBACK_NATIVE_EQUIVALENT_MM;
        currentFocalLengthMm = Math.round(FocalLengthMapper.FALLBACK_NATIVE_EQUIVALENT_MM);
        currentZoomRatio = 1.0f;
    }

    private ResolutionSelector createPreviewResolutionSelector() {
        return createResolutionSelector(
                new Size(960, 720),
                ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER);
    }

    private ResolutionSelector createResolutionSelector(ResolutionPreset preset) {
        return createResolutionSelector(
                new Size(preset.getLandscapeWidth(), preset.getLandscapeHeight()),
                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER);
    }

    private ResolutionSelector createResolutionSelector(Size targetSize, int fallbackRule) {
        return new ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(new ResolutionStrategy(targetSize, fallbackRule))
                .build();
    }

    private boolean tryBindUseCases(int facing, ResolutionSelector previewSelector,
                                    ResolutionSelector captureSelector,
                                    int previewRotation, int captureRotation) {
        if (cameraProvider == null) {
            return false;
        }
        Preview preview = new Preview.Builder()
                .setResolutionSelector(previewSelector)
                .setTargetFrameRate(new Range<>(15, 30))
                .setTargetRotation(previewRotation)
                .build();
        preview.setSurfaceProvider(previewView.getSurfaceProvider());

        ImageCapture capture = new ImageCapture.Builder()
                .setResolutionSelector(captureSelector)
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .setTargetRotation(captureRotation)
                .build();
        CameraSelector cameraSelector = facing == CameraSelector.LENS_FACING_FRONT
                ? CameraSelector.DEFAULT_FRONT_CAMERA
                : CameraSelector.DEFAULT_BACK_CAMERA;
        try {
            Camera camera = cameraProvider.bindToLifecycle(this, cameraSelector, preview, capture);
            activeCamera = camera;
            cameraControl = camera.getCameraControl();
            imageCapture = capture;
            lensFacing = facing;
            hasFlashUnit = camera.getCameraInfo().hasFlashUnit();
            applyFlashSettingsToCapture(capture);
            configureExposure(camera);
            nativeEquivalentFocalMm = readNativeEquivalentFocalLength(camera);
            currentTargetFocalMm = ZoomRestoreState.targetForBoundLens(
                    facing == CameraSelector.LENS_FACING_BACK, rearTargetFocalMm,
                    nativeEquivalentFocalMm);
            cameraBound = true;
            observeZoom(camera);
            observeCameraState(camera);
            return true;
        } catch (RuntimeException error) {
            Log.w(TAG, "Unable to bind camera lens " + facing, error);
            return false;
        }
    }

    private void configureExposure(Camera camera) {
        ExposureState state = camera.getCameraInfo().getExposureState();
        exposureSupported = state.isExposureCompensationSupported();
        if (exposureSupported) {
            exposureRange = state.getExposureCompensationRange();
            Rational step = state.getExposureCompensationStep();
            exposureStep = step == null ? 0f : step.floatValue();
            exposureIndex = clampExposureIndex(state.getExposureCompensationIndex());
        } else {
            exposureRange = null;
            exposureStep = 0f;
            exposureIndex = 0;
        }
    }

    private int clampExposureIndex(int index) {
        if (exposureRange == null) {
            return index;
        }
        return Math.max(exposureRange.getLower(), Math.min(exposureRange.getUpper(), index));
    }

    @OptIn(markerClass = ExperimentalCamera2Interop.class)
    @SuppressWarnings("deprecation")
    private float readNativeEquivalentFocalLength(Camera camera) {
        try {
            Camera2CameraInfo cameraInfo = Camera2CameraInfo.from(camera.getCameraInfo());
            SizeF sensorSize = cameraInfo.getCameraCharacteristic(
                    CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
            float[] focalLengths = cameraInfo.getCameraCharacteristic(
                    CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
            if (sensorSize == null || focalLengths == null || focalLengths.length == 0) {
                return FocalLengthMapper.FALLBACK_NATIVE_EQUIVALENT_MM;
            }
            return FocalLengthMapper.nativeEquivalentFocalLength(
                    sensorSize.getWidth(), sensorSize.getHeight(), focalLengths[0]);
        } catch (RuntimeException | LinkageError error) {
            Log.w(TAG, "Unable to read Camera2 focal metadata", error);
            return FocalLengthMapper.FALLBACK_NATIVE_EQUIVALENT_MM;
        }
    }

    private void observeZoom(Camera camera) {
        if (zoomStateLiveData != null) {
            zoomStateLiveData.removeObservers(this);
            zoomStateLiveData = null;
        }
        zoomStateLiveData = camera.getCameraInfo().getZoomState();
        zoomState = zoomStateLiveData.getValue();
        currentZoomRatio = zoomState == null ? 1.0f : zoomState.getZoomRatio();
        currentFocalLengthMm = FocalLengthMapper.effectiveFocalLengthMm(
                nativeEquivalentFocalMm, currentZoomRatio);
        zoomStateLiveData.observe(this, state -> {
            zoomState = state;
            if (state != null) {
                currentZoomRatio = state.getZoomRatio();
                currentFocalLengthMm = FocalLengthMapper.effectiveFocalLengthMm(
                        nativeEquivalentFocalMm, currentZoomRatio);
            }
            updateZoomUi();
        });
    }

    private void observeCameraState(Camera camera) {
        if (cameraStateLiveData != null) {
            cameraStateLiveData.removeObservers(this);
            cameraStateLiveData = null;
        }
        cameraStateLiveData = camera.getCameraInfo().getCameraState();
        cameraStateLiveData.observe(this, state -> {
            if (state == null) {
                return;
            }
            boolean open = state.getType() == CameraState.Type.OPEN;
            boolean hasError = state.getError() != null;
            if (ZoomRestoreState.shouldReapplyOnCameraState(open, hasError)) {
                // Camera2 may reset lens zoom while the session reopens after Gallery; lock it
                // back to the HUD target every time a healthy OPEN state arrives.
                applyCurrentZoomImmediate();
            }
        });
    }

    private void handleTapToFocus(float x, float y) {
        if (activeCamera == null || cameraControl == null || !cameraBound) {
            return;
        }
        try {
            MeteringPoint point = previewView.getMeteringPointFactory().createPoint(x, y);
            FocusMeteringAction action = new FocusMeteringAction.Builder(
                    point, FocusMeteringAction.FLAG_AF | FocusMeteringAction.FLAG_AE)
                    .setAutoCancelDuration(3, TimeUnit.SECONDS)
                    .build();
            ListenableFuture<FocusMeteringResult> focusFuture = cameraControl.startFocusAndMetering(action);
            focusReticleView.showAt(x, y);
            previewView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            focusFuture.addListener(() -> {
                try {
                    FocusMeteringResult result = focusFuture.get();
                    if (!result.isFocusSuccessful()) {
                        Log.d(TAG, "Focus completed without lock confirmation");
                    }
                } catch (Exception error) {
                    Log.d(TAG, "Focus action ended without result", error);
                }
            }, ContextCompat.getMainExecutor(this));
        } catch (RuntimeException error) {
            Log.w(TAG, "Unable to start focus and metering", error);
        }
    }

    private void toggleEvStepper() {
        if (evStepper.getVisibility() == View.VISIBLE) {
            hideEvStepper();
            return;
        }
        if (cameraControl == null || !exposureSupported || exposureRange == null) {
            Toast.makeText(this, R.string.exposure_unavailable, Toast.LENGTH_SHORT).show();
            updateExposureUi();
            return;
        }
        evStepper.setVisibility(View.VISIBLE);
        scheduleEvStepperCollapse();
    }

    private void scheduleEvStepperCollapse() {
        mainHandler.removeCallbacks(evStepperCollapseRunnable);
        mainHandler.postDelayed(evStepperCollapseRunnable, EV_STEPPER_COLLAPSE_DELAY_MS);
    }

    private void hideEvStepper() {
        mainHandler.removeCallbacks(evStepperCollapseRunnable);
        if (evStepper != null) {
            evStepper.setVisibility(View.GONE);
        }
    }

    private void adjustExposure(int delta) {
        if (cameraControl == null || !exposureSupported || exposureRange == null) {
            Toast.makeText(this, R.string.exposure_unavailable, Toast.LENGTH_SHORT).show();
            updateExposureUi();
            return;
        }
        int next = clampExposureIndex(exposureIndex + delta);
        if (next == exposureIndex) {
            return;
        }
        exposureIndex = next;
        try {
            cameraControl.setExposureCompensationIndex(next);
        } catch (RuntimeException error) {
            Log.w(TAG, "Unable to set exposure compensation", error);
        }
        updateExposureUi();
        if (evStepper.getVisibility() == View.VISIBLE) {
            scheduleEvStepperCollapse();
        }
    }

    private ZoomState currentZoomState() {
        if (zoomState != null) {
            return zoomState;
        }
        return zoomStateLiveData == null ? null : zoomStateLiveData.getValue();
    }

    private static boolean isZoomSupported(ZoomState state) {
        return state != null && state.getMaxZoomRatio() > state.getMinZoomRatio() + 0.05f;
    }

    /**
     * Re-applies the active manual focal target directly without animation. Called after binding,
     * on resume, and whenever CameraX reports the camera session reopened.
     */
    private void applyCurrentZoomImmediate() {
        cancelZoomAnimation();
        final CameraControl control = cameraControl;
        final ZoomState state = currentZoomState();
        if (control == null || !cameraBound) {
            currentZoomRatio = state == null ? currentZoomRatio : state.getZoomRatio();
            currentFocalLengthMm = FocalLengthMapper.effectiveFocalLengthMm(
                    nativeEquivalentFocalMm, currentZoomRatio);
            updateZoomUi();
            return;
        }
        if (state != null && !isZoomSupported(state)) {
            // Fixed-lens camera: reset the active target cleanly to its native focal length.
            currentTargetFocalMm = ZoomRestoreState.fallbackNativeTarget(nativeEquivalentFocalMm);
            currentZoomRatio = state.getZoomRatio();
            currentFocalLengthMm = FocalLengthMapper.effectiveFocalLengthMm(
                    nativeEquivalentFocalMm, currentZoomRatio);
            updateZoomUi();
            return;
        }
        float minZoom = isZoomSupported(state)
                ? state.getMinZoomRatio() : FALLBACK_MIN_ZOOM_RATIO;
        float maxZoom = isZoomSupported(state)
                ? state.getMaxZoomRatio() : FALLBACK_MAX_ZOOM_RATIO;
        float targetRatio = ZoomRestoreState.restoreRatio(
                currentTargetFocalMm, nativeEquivalentFocalMm, minZoom, maxZoom);
        currentZoomRatio = targetRatio;
        currentFocalLengthMm = FocalLengthMapper.effectiveFocalLengthMm(
                nativeEquivalentFocalMm, targetRatio);
        updateZoomUi();
        try {
            ListenableFuture<Void> zoomFuture = control.setZoomRatio(targetRatio);
            zoomFuture.addListener(() -> {
                try {
                    zoomFuture.get();
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException | CancellationException error) {
                    Log.w(TAG, "Unable to apply restored zoom ratio", error);
                }
            }, ContextCompat.getMainExecutor(this));
        } catch (RuntimeException error) {
            Log.w(TAG, "Unable to apply zoom ratio immediately", error);
        }
    }

    private void animateZoomToFocal(int targetFocalMm) {
        final CameraControl control = cameraControl;
        final ZoomState state = currentZoomState();
        if (control == null || !cameraBound || !isZoomSupported(state)) {
            updateZoomUi();
            return;
        }
        cancelZoomAnimation();
        float minZoom = state.getMinZoomRatio();
        float maxZoom = state.getMaxZoomRatio();
        float targetRatio = FocalLengthMapper.zoomRatioForFocalLength(
                targetFocalMm, nativeEquivalentFocalMm, minZoom, maxZoom);
        float startRatio = currentZoomRatio;
        currentTargetFocalMm = targetFocalMm;
        if (lensFacing == CameraSelector.LENS_FACING_BACK && statePrefs != null) {
            rearTargetFocalMm = targetFocalMm;
            statePrefs.edit().putInt(KEY_ZOOM_TARGET_FOCAL_MM, rearTargetFocalMm).apply();
        }
        currentFocalLengthMm = FocalLengthMapper.effectiveFocalLengthMm(
                nativeEquivalentFocalMm, targetRatio);
        updateZoomUi();

        final int generation = ++zoomAnimationGeneration;
        final ValueAnimator animator = ValueAnimator.ofFloat(startRatio, targetRatio);
        animator.setDuration(ZOOM_ANIMATION_DURATION_MS);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(animation -> {
            if (generation != zoomAnimationGeneration || cameraControl != control) {
                return;
            }
            float ratio = (float) animation.getAnimatedValue();
            currentZoomRatio = ratio;
            currentFocalLengthMm = FocalLengthMapper.effectiveFocalLengthMm(
                    nativeEquivalentFocalMm, ratio);
            try {
                control.setZoomRatio(ratio);
            } catch (RuntimeException error) {
                Log.w(TAG, "Unable to set animated zoom ratio", error);
            }
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                if (generation != zoomAnimationGeneration || cameraControl != control) {
                    return;
                }
                zoomAnimator = null;
                currentZoomRatio = targetRatio;
                currentFocalLengthMm = FocalLengthMapper.effectiveFocalLengthMm(
                        nativeEquivalentFocalMm, targetRatio);
                updateZoomUi();
                try {
                    control.setZoomRatio(targetRatio);
                } catch (RuntimeException error) {
                    Log.w(TAG, "Unable to finalize animated zoom ratio", error);
                }
            }
        });
        zoomAnimator = animator;
        animator.start();
    }

    private void cancelZoomAnimation() {
        zoomAnimationGeneration++;
        if (zoomAnimator != null) {
            zoomAnimator.cancel();
            zoomAnimator = null;
        }
    }

    private void cycleZoom() {
        final ZoomState state = currentZoomState();
        if (cameraControl == null || !cameraBound || !isZoomSupported(state)) {
            Toast.makeText(this, R.string.zoom_unavailable, Toast.LENGTH_SHORT).show();
            updateZoomUi();
            return;
        }
        int[] options = FocalLengthMapper.buildManualFocalCycle(
                nativeEquivalentFocalMm, state.getMinZoomRatio(), state.getMaxZoomRatio());
        if (options.length == 0) {
            Toast.makeText(this, R.string.zoom_unavailable, Toast.LENGTH_SHORT).show();
            return;
        }
        int nextFocal = ZoomRestoreState.nextManualFocal(currentTargetFocalMm, options);
        if (nextFocal > 0) {
            animateZoomToFocal(nextFocal);
        }
    }

    private String formatFocalHud(int focalMm) {
        return focalMm + "MM";
    }

    private void updateFrameHud() {
        if (hudFrameCounter == null) {
            return;
        }
        if (rollMode) {
            hudFrameCounter.setText(getString(
                    R.string.hud_frame_roll_format, rollCount, RollStore.ROLL_CAPACITY));
            hudFrameCounter.setTextColor(getColor(R.color.accent));
        } else {
            hudFrameCounter.setText(getString(R.string.hud_frame_format, frameCounter));
            hudFrameCounter.setTextColor(getColor(R.color.fg));
        }
    }

    private void updateExposureUi() {
        if (!exposureSupported || exposureRange == null) {
            hudExposure.setText(R.string.hud_ev_unsupported);
            hideEvStepper();
            evStepMinus.setEnabled(false);
            evStepPlus.setEnabled(false);
            evStepMinus.setAlpha(0.35f);
            evStepPlus.setAlpha(0.35f);
            return;
        }
        hudExposure.setText(getString(R.string.hud_ev_format, exposureIndex * exposureStep));
        boolean canDecrease = exposureIndex > exposureRange.getLower();
        boolean canIncrease = exposureIndex < exposureRange.getUpper();
        evStepMinus.setEnabled(canDecrease);
        evStepPlus.setEnabled(canIncrease);
        evStepMinus.setAlpha(canDecrease ? 1f : 0.35f);
        evStepPlus.setAlpha(canIncrease ? 1f : 0.35f);
    }

    private void updateZoomUi() {
        boolean available = cameraBound && cameraControl != null
                && isZoomSupported(currentZoomState());
        int displayFocal = currentTargetFocalMm > 0
                ? currentTargetFocalMm
                : Math.round(FocalLengthMapper.FALLBACK_NATIVE_EQUIVALENT_MM);
        hudZoom.setText(formatFocalHud(displayFocal));
        hudZoom.setAlpha(available ? 1f : 0.35f);
    }

    @SuppressWarnings("deprecation")
    private int currentDisplayRotation() {
        Display display = previewView.getDisplay();
        if (display == null) {
            display = getWindowManager().getDefaultDisplay();
        }
        return display == null ? Surface.ROTATION_0 : display.getRotation();
    }

    private void onCameraUnavailable() {
        if (isDestroyed()) {
            return;
        }
        clearCameraReferences();
        updateFlashUi();
        updateFrontFlashAimingState();
        updateExposureUi();
        updateZoomUi();
        updateShutterEnabled();
        Toast.makeText(this, R.string.camera_bind_failed, Toast.LENGTH_SHORT).show();
    }

    private void toggleLens() {
        if (rollExportInProgress) {
            return;
        }
        if (autoBurstController.isBurstInProgress()) {
            cancelPendingAutoBurst();
        }
        if (isCapturing || cameraBindingInProgress) {
            return;
        }
        cancelZoomAnimation();
        lensFacing = lensFacing == CameraSelector.LENS_FACING_BACK
                ? CameraSelector.LENS_FACING_FRONT
                : CameraSelector.LENS_FACING_BACK;
        updateLensUi();
        updateFlashUi();
        updateFrontFlashAimingState();
        if (cameraProvider != null) {
            bindCameraUseCases();
        } else if (hasCameraPermission()) {
            startCamera();
        }
    }

    private void cycleFlashMode() {
        if (imageCapture == null || !cameraBound) {
            return;
        }
        boolean front = lensFacing == CameraSelector.LENS_FACING_FRONT;
        if (!flashController.isFlashSupported(front, hasFlashUnit)) {
            updateFlashUi();
            Toast.makeText(this, R.string.flash_unavailable, Toast.LENGTH_SHORT).show();
            return;
        }
        flashController.cycleFlash(front, hasFlashUnit);
        applyFlashSettingsToCapture(imageCapture);
        updateFlashUi();
        updateFrontFlashAimingState();
    }

    private void applyFlashSettingsToCapture(ImageCapture capture) {
        if (capture == null) {
            return;
        }
        boolean front = lensFacing == CameraSelector.LENS_FACING_FRONT;
        int resolved = flashController.resolveFlashMode(front, hasFlashUnit);
        int cameraXMode;
        switch (resolved) {
            case FlashController.MODE_ON:
                cameraXMode = ImageCapture.FLASH_MODE_ON;
                break;
            case FlashController.MODE_SCREEN:
                cameraXMode = ImageCapture.FLASH_MODE_SCREEN;
                break;
            case FlashController.MODE_OFF:
            default:
                cameraXMode = ImageCapture.FLASH_MODE_OFF;
                break;
        }
        try {
            if (front) {
                // CameraX requires a ScreenFlash instance before FLASH_MODE_SCREEN is applied.
                capture.setScreenFlash(screenFlash);
                capture.setFlashMode(cameraXMode);
            } else {
                // Returning to a rear camera must reset the mode and detach ScreenFlash.
                capture.setFlashMode(cameraXMode);
                capture.setScreenFlash(null);
            }
        } catch (RuntimeException error) {
            Log.w(TAG, "Unable to configure capture flash", error);
        }
    }

    private void updateFlashUi() {
        boolean front = lensFacing == CameraSelector.LENS_FACING_FRONT;
        boolean supported = flashController.isFlashSupported(front, hasFlashUnit);
        boolean enabled = flashController.isFlashEnabled(front, hasFlashUnit);
        flashButton.setEnabled(supported);
        flashButton.setAlpha(supported ? 1f : 0.45f);
        flashButton.setImageResource(enabled ? R.drawable.ic_flash_on : R.drawable.ic_flash_off);
        flashButton.setImageTintList(ColorStateList.valueOf(
                getColor(enabled ? R.color.fg : R.color.mode_inactive)));
        if (front) {
            flashButton.setContentDescription(getString(R.string.screen_flash));
        } else {
            flashButton.setContentDescription(getString(enabled ? R.string.flash_on : R.string.flash_off));
        }
    }

    private void updateFrontFlashAimingState() {
        if (frontFillBorder == null) {
            return;
        }
        boolean aiming = lensFacing == CameraSelector.LENS_FACING_FRONT
                && flashController.isFrontScreenFlashEnabled();
        if (aiming) {
            frontFillBorder.setFlashTintColor(currentScreenFlashTint());
            frontFillBorder.setVisibility(View.VISIBLE);
            if (!screenFlashPulseActive) {
                applyWindowBrightness(flashController.startFramingBrightness(currentWindowBrightness()));
            }
        } else {
            frontFillBorder.setVisibility(View.GONE);
            if (screenFlashPulseActive) {
                clearScreenFlashUi();
            } else {
                applyWindowBrightness(flashController.restoreBrightness());
            }
        }
    }

    private int currentScreenFlashTint() {
        return chamberManager.getCurrentStyle().getScreenFlashTint();
    }

    private float currentWindowBrightness() {
        Window window = getWindow();
        return window == null ? FlashController.BRIGHTNESS_NONE
                : window.getAttributes().screenBrightness;
    }

    private void applyWindowBrightness(float brightness) {
        Window window = getWindow();
        if (window == null) {
            return;
        }
        WindowManager.LayoutParams attributes = window.getAttributes();
        if (Float.compare(attributes.screenBrightness, brightness) == 0) {
            return;
        }
        attributes.screenBrightness = brightness;
        attributes.preferredRefreshRate = PREFERRED_REFRESH_RATE_HZ;
        window.setAttributes(attributes);
    }

    private void applyScreenFlashUi(long expirationTimeMillis,
                                    ImageCapture.ScreenFlashListener listener) {
        if (isDestroyed()) {
            listener.onCompleted();
            return;
        }
        cancelScreenFlashCallbacks();
        screenFlashPulseActive = true;
        int tint = currentScreenFlashTint();
        if (frontFillBorder != null) {
            frontFillBorder.setFlashTintColor(tint);
            frontFillBorder.setVisibility(lensFacing == CameraSelector.LENS_FACING_FRONT
                    && flashController.isFrontScreenFlashEnabled() ? View.VISIBLE : View.GONE);
        }
        applyWindowBrightness(flashController.startPulseBrightness(currentWindowBrightness()));
        if (screenFlashOverlay != null) {
            screenFlashOverlay.setBackgroundColor(0xFF000000 | (tint & 0x00FFFFFF));
            screenFlashOverlay.animate().cancel();
            screenFlashOverlay.setVisibility(View.VISIBLE);
            screenFlashOverlay.setAlpha(0f);
            screenFlashOverlay.animate()
                    .alpha(1f)
                    .setDuration(SCREEN_FLASH_FADE_IN_MS)
                    .start();
        }
        Runnable complete = () -> {
            pendingScreenFlashComplete = null;
            listener.onCompleted();
        };
        pendingScreenFlashComplete = complete;
        mainHandler.postDelayed(complete, SCREEN_FLASH_COMPLETION_DELAY_MS);
        long timeout = Math.min(SCREEN_FLASH_MAX_TIMEOUT_MS,
                Math.max(SCREEN_FLASH_MIN_TIMEOUT_MS,
                        expirationTimeMillis - System.currentTimeMillis()));
        Runnable safety = () -> {
            pendingScreenFlashSafety = null;
            clearScreenFlashUi();
        };
        pendingScreenFlashSafety = safety;
        mainHandler.postDelayed(safety, timeout);
    }

    private void clearScreenFlashUi() {
        if (isDestroyed()) {
            return;
        }
        cancelScreenFlashCallbacks();
        screenFlashPulseActive = false;
        if (screenFlashOverlay != null) {
            screenFlashOverlay.animate().cancel();
            if (screenFlashOverlay.getVisibility() == View.VISIBLE) {
                screenFlashOverlay.animate()
                        .alpha(0f)
                        .setDuration(SCREEN_FLASH_FADE_OUT_MS)
                        .withEndAction(() -> {
                            if (!screenFlashPulseActive && screenFlashOverlay != null) {
                                screenFlashOverlay.setVisibility(View.GONE);
                            }
                        })
                        .start();
            } else {
                screenFlashOverlay.setAlpha(0f);
                screenFlashOverlay.setVisibility(View.GONE);
            }
        }
        boolean aiming = lensFacing == CameraSelector.LENS_FACING_FRONT
                && flashController.isFrontScreenFlashEnabled();
        if (frontFillBorder != null) {
            frontFillBorder.setVisibility(aiming ? View.VISIBLE : View.GONE);
        }
        applyWindowBrightness(flashController.clearPulseBrightness(aiming));
    }

    private void cancelScreenFlashCallbacks() {
        if (pendingScreenFlashComplete != null) {
            mainHandler.removeCallbacks(pendingScreenFlashComplete);
            pendingScreenFlashComplete = null;
        }
        if (pendingScreenFlashSafety != null) {
            mainHandler.removeCallbacks(pendingScreenFlashSafety);
            pendingScreenFlashSafety = null;
        }
    }

    private void releaseScreenFlashForBackground() {
        cancelScreenFlashCallbacks();
        screenFlashPulseActive = false;
        if (screenFlashOverlay != null) {
            screenFlashOverlay.animate().cancel();
            screenFlashOverlay.setAlpha(0f);
            screenFlashOverlay.setVisibility(View.GONE);
        }
        if (frontFillBorder != null) {
            frontFillBorder.setVisibility(View.GONE);
        }
        applyWindowBrightness(flashController.restoreBrightness());
    }

    private void updateLensUi() {
        boolean front = lensFacing == CameraSelector.LENS_FACING_FRONT;
        lensButton.setContentDescription(getString(front ? R.string.lens_front : R.string.lens_rear));
    }

    private void updateShutterEnabled() {
        boolean canShoot = hasCameraPermission() && cameraBound && !isCapturing
                && !inFlightCapture && !permissionPanelVisible && !rollExportInProgress
                && canAcceptCaptureJob();
        revolverView.setShutterEnabled(canShoot);
    }

    private boolean canAcceptCaptureJob() {
        return processingExecutor != null && !processingExecutor.isShutdown()
                && pendingCaptureJobs.get() < MAX_PENDING_CAPTURE_JOBS;
    }

    private void onShutterPressed() {
        if (isCapturing || inFlightCapture || rollExportInProgress) {
            return;
        }
        if (!hasCameraPermission()) {
            showPermissionPanel(true);
            return;
        }
        final ImageCapture capture = imageCapture;
        if (capture == null || !cameraBound) {
            Toast.makeText(this, R.string.camera_unavailable, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!canAcceptCaptureJob()) {
            // Queue is briefly full: keep the shutter disabled until a worker frees a slot.
            updateShutterEnabled();
            return;
        }

        final int selectedChamber = revolverView.settleNow();
        chamberManager.setChamber(selectedChamber);
        final FilmStyle capturedStyle = chamberManager.getCurrentStyle();
        final boolean mirror = lensFacing == CameraSelector.LENS_FACING_FRONT;
        final boolean intoRoll = rollMode;
        final long captureTimeMillis = System.currentTimeMillis();
        final ResolutionPreset capturePreset = resolutionPreset;
        final CameraAspectRatio captureAspectRatio = aspectRatio;
        final int capturedFocalLengthMm = currentFocalLengthMm;
        final int captureToken = ++captureGeneration;
        if (intoRoll) {
            hideStyleBadgeImmediately();
        }

        if (capturedStyle.isDoubleExposure()) {
            final int burstSessionId = autoBurstController.beginBurst();
            if (burstSessionId < 0) {
                return;
            }
            isCapturing = true;
            playShutterFeedback();
            updateShutterEnabled();
            updateModeUi();
            updateFirePrompt();
            final CaptureRequest request = new CaptureRequest(
                    capturedStyle, mirror, intoRoll, captureTimeMillis, capturePreset,
                    captureAspectRatio, capturedFocalLengthMm, captureToken, selectedChamber,
                    burstSessionId);
            pendingBurstRequest = request;
            boolean started = startImageCapture(capture,
                    new ImageCapture.OnImageCapturedCallback() {
                        @Override
                        public void onCaptureSuccess(@NonNull ImageProxy image) {
                            unlockInFlightCapture();
                            JpegFrame frame;
                            try {
                                frame = extractJpegFrame(image);
                            } catch (RuntimeException error) {
                                Log.e(TAG, "Unable to extract first HOLGA frame", error);
                                abortAutoBurst(R.string.capture_failed, captureToken);
                                return;
                            }
                            if (isDestroyed() || request.captureToken != captureGeneration
                                    || !autoBurstController.onFirstFrameCaptured(
                                    burstSessionId)) {
                                if (!isDestroyed()) {
                                    releaseCaptureLock(captureToken);
                                }
                                return;
                            }
                            pendingBurstFirstFrame = frame;
                            Runnable secondShot = () -> {
                                pendingBurstSecondRunnable = null;
                                captureAutoBurstSecondFrame(request);
                            };
                            pendingBurstSecondRunnable = secondShot;
                            mainHandler.postDelayed(
                                    secondShot, AutoBurstController.BURST_DELAY_MS);
                        }

                        @Override
                        public void onError(@NonNull ImageCaptureException exception) {
                            unlockInFlightCapture();
                            if (isDestroyed() || request.captureToken != captureGeneration
                                    || !autoBurstController.isActive(burstSessionId)) {
                                return;
                            }
                            Log.e(TAG, "HOLGA first frame failed", exception);
                            abortAutoBurst(R.string.capture_failed, captureToken);
                        }
                    });
            if (!started) {
                abortAutoBurst(R.string.capture_failed, captureToken);
            }
            return;
        }

        chamberManager.markCurrentSpent();
        revolverView.markChamberSpent(selectedChamber);
        isCapturing = true;
        playShutterFeedback();
        updateShutterEnabled();
        updateModeUi();

        // AUTO advances +1 immediately; LOCK keeps the current chamber and camera active.
        chamberManager.advanceAfterShot(drumLocked);
        if (!drumLocked) {
            revolverView.advanceOneChamber();
        }

        final CaptureRequest request = new CaptureRequest(
                capturedStyle, mirror, intoRoll, captureTimeMillis, capturePreset,
                captureAspectRatio, capturedFocalLengthMm, captureToken, selectedChamber, 0);
        boolean started = startImageCapture(capture,
                new ImageCapture.OnImageCapturedCallback() {
                    @Override
                    public void onCaptureSuccess(@NonNull ImageProxy image) {
                        unlockInFlightCapture();
                        JpegFrame frame;
                        try {
                            frame = extractJpegFrame(image);
                        } catch (RuntimeException error) {
                            Log.e(TAG, "Unable to extract JPEG frame", error);
                            finishCaptureWithError(R.string.capture_failed, captureToken);
                            return;
                        }
                        if (request.aspectRatio == CameraAspectRatio.HALF_FRAME) {
                            startHalfFrameCaptureProcessing(frame, request);
                            return;
                        }
                        releaseCaptureLock(captureToken);
                        if (!enqueueJpegJob(() -> processCapturedJpeg(frame, request))) {
                            finishCaptureWithError(R.string.processing_failed, captureToken);
                        }
                    }

                    @Override
                    public void onError(@NonNull ImageCaptureException exception) {
                        unlockInFlightCapture();
                        Log.e(TAG, "ImageCapture failed", exception);
                        finishCaptureWithError(R.string.capture_failed, captureToken);
                    }
                });
        if (!started) {
            finishCaptureWithError(R.string.capture_failed, captureToken);
        }
    }

    private void captureAutoBurstSecondFrame(CaptureRequest request) {
        if (isDestroyed() || !autoBurstController.isWaitingForSecond(request.burstSessionId)
                || pendingBurstFirstFrame == null) {
            if (!isDestroyed()) {
                abortAutoBurst(R.string.capture_failed, request.captureToken);
            }
            return;
        }
        final ImageCapture capture = imageCapture;
        if (capture == null || !cameraBound) {
            abortAutoBurst(R.string.camera_unavailable, request.captureToken);
            return;
        }
        soundHelper.playShutter();
        boolean started = startImageCapture(capture,
                new ImageCapture.OnImageCapturedCallback() {
                    @Override
                    public void onCaptureSuccess(@NonNull ImageProxy image) {
                        unlockInFlightCapture();
                        if (!autoBurstController.isWaitingForSecond(request.burstSessionId)) {
                            closeImageProxy(image);
                            return;
                        }
                        JpegFrame secondFrame;
                        try {
                            secondFrame = extractJpegFrame(image);
                        } catch (RuntimeException error) {
                            Log.e(TAG, "Unable to extract second HOLGA frame", error);
                            abortAutoBurst(R.string.capture_failed, request.captureToken);
                            return;
                        }
                        final JpegFrame firstFrame = pendingBurstFirstFrame;
                        pendingBurstFirstFrame = null;
                        pendingBurstRequest = null;
                        autoBurstController.finishBurst(request.burstSessionId);

                        chamberManager.setChamber(request.chamberIndex);
                        chamberManager.markCurrentSpent();
                        revolverView.markChamberSpent(request.chamberIndex);
                        chamberManager.advanceAfterShot(drumLocked);
                        if (!drumLocked) {
                            revolverView.advanceOneChamber();
                        }
                        if (request.aspectRatio == CameraAspectRatio.HALF_FRAME) {
                            updateFirePrompt();
                            if (firstFrame == null) {
                                finishCaptureWithError(
                                        R.string.processing_failed, request.captureToken);
                                return;
                            }
                            startHalfFrameAutoDoubleProcessing(
                                    firstFrame, secondFrame, request);
                            return;
                        }
                        releaseCaptureLock(request.captureToken);
                        updateFirePrompt();

                        if (firstFrame == null) {
                            finishCaptureWithError(
                                    R.string.processing_failed, request.captureToken);
                            return;
                        }
                        if (!enqueueJpegJob(() -> processAutoDoubleJpeg(
                                firstFrame, secondFrame, request))) {
                            finishCaptureWithError(
                                    R.string.processing_failed, request.captureToken);
                        }
                    }

                    @Override
                    public void onError(@NonNull ImageCaptureException exception) {
                        unlockInFlightCapture();
                        if (isDestroyed() || !autoBurstController.isActive(
                                request.burstSessionId)) {
                            return;
                        }
                        Log.e(TAG, "HOLGA second frame failed", exception);
                        abortAutoBurst(R.string.capture_failed, request.captureToken);
                    }
                });
        if (!started) {
            abortAutoBurst(R.string.capture_failed, request.captureToken);
        }
    }

    private void abortAutoBurst(int messageRes, int captureToken) {
        if (pendingBurstSecondRunnable != null) {
            mainHandler.removeCallbacks(pendingBurstSecondRunnable);
            pendingBurstSecondRunnable = null;
        }
        pendingBurstFirstFrame = null;
        pendingBurstRequest = null;
        autoBurstController.cancel();
        updateFirePrompt();
        finishCaptureWithError(messageRes, captureToken);
    }

    private void releaseCaptureLock(int captureToken) {
        if (captureToken != captureGeneration || !isCapturing) {
            return;
        }
        isCapturing = false;
        updateModeUi();
        updateShutterEnabled();
    }

    /**
     * Serializes CameraX takePicture calls; the flag is released immediately at the top of both
     * onCaptureSuccess and onError, before any JPEG decode or FilmProcessor work is dispatched.
     */
    private boolean startImageCapture(ImageCapture capture,
                                      ImageCapture.OnImageCapturedCallback callback) {
        if (inFlightCapture) {
            return false;
        }
        inFlightCapture = true;
        try {
            capture.takePicture(ContextCompat.getMainExecutor(this), callback);
            return true;
        } catch (RuntimeException error) {
            inFlightCapture = false;
            Log.e(TAG, "Unable to start ImageCapture", error);
            return false;
        }
    }

    private void unlockInFlightCapture() {
        inFlightCapture = false;
        if (!isDestroyed()) {
            updateShutterEnabled();
        }
    }

    private static JpegFrame extractJpegFrame(ImageProxy image) {
        try {
            int format = image.getFormat();
            if (format != ImageFormat.JPEG && format != ImageFormat.JPEG_R) {
                throw new IllegalArgumentException("Unsupported capture format: " + format);
            }
            ImageProxy.PlaneProxy[] planes = image.getPlanes();
            if (planes == null || planes.length == 0) {
                throw new IllegalArgumentException("ImageProxy has no JPEG plane");
            }
            ByteBuffer buffer = planes[0].getBuffer();
            buffer.rewind();
            byte[] bytes = new byte[buffer.remaining()];
            buffer.get(bytes);
            int rotationDegrees = image.getImageInfo().getRotationDegrees();
            return new JpegFrame(bytes, rotationDegrees);
        } finally {
            closeImageProxy(image);
        }
    }

    private boolean enqueueJpegJob(Runnable work) {
        if (!canAcceptCaptureJob()) {
            return false;
        }
        pendingCaptureJobs.incrementAndGet();
        if (pendingCaptureJobs.get() >= MAX_PENDING_CAPTURE_JOBS && !isDestroyed()) {
            // Immediately pause the shutter at capacity; the worker completion re-enables it.
            updateShutterEnabled();
        }
        try {
            processingExecutor.execute(() -> {
                try {
                    work.run();
                } finally {
                    pendingCaptureJobs.decrementAndGet();
                    if (!isDestroyed()) {
                        mainHandler.post(this::updateShutterEnabled);
                    }
                }
            });
            return true;
        } catch (RejectedExecutionException error) {
            pendingCaptureJobs.decrementAndGet();
            Log.w(TAG, "Processing queue rejected job", error);
            return false;
        }
    }

    private static void closeImageProxy(ImageProxy image) {
        try {
            image.close();
        } catch (RuntimeException error) {
            Log.w(TAG, "ImageProxy close failed", error);
        }
    }

    private void playShutterFeedback() {
        playShutterFeedback(0.82f);
    }

    private void playShutterFeedback(float flashAlpha) {
        soundHelper.playShutter();
        boolean screenFlashActive = lensFacing == CameraSelector.LENS_FACING_FRONT
                && flashController.isFrontScreenFlashEnabled();
        if (screenFlashActive) {
            shutterFlash.animate().cancel();
            shutterFlash.setAlpha(0f);
            shutterFlash.setVisibility(View.GONE);
            return;
        }
        shutterFlash.animate().cancel();
        shutterFlash.setAlpha(0f);
        shutterFlash.setVisibility(View.VISIBLE);
        shutterFlash.animate()
                .alpha(flashAlpha)
                .setDuration(45L)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> {
                    if (isDestroyed()) {
                        return;
                    }
                    shutterFlash.animate()
                            .alpha(0f)
                            .setDuration(170L)
                            .withEndAction(() -> {
                                if (!isDestroyed()) {
                                    shutterFlash.setVisibility(View.GONE);
                                }
                            })
                            .start();
                })
                .start();
    }

    private void startHalfFrameCaptureProcessing(JpegFrame frame, CaptureRequest request) {
        if (halfFrameSession.hasFirstHalf()) {
            HalfFrameSession.Half firstHalf = takeArmedHalfFrameForSecondShot();
            if (!enqueueJpegJob(() -> processHalfFrameSecond(frame, firstHalf, request))) {
                finishCaptureWithError(R.string.processing_failed, request.captureToken);
            }
        } else {
            if (!enqueueJpegJob(() -> processHalfFrameFirst(frame, request))) {
                finishCaptureWithError(R.string.processing_failed, request.captureToken);
            }
        }
    }

    private void startHalfFrameAutoDoubleProcessing(JpegFrame firstFrame, JpegFrame secondFrame,
                                                    CaptureRequest request) {
        HalfFrameSession.Half existingFirst = halfFrameSession.hasFirstHalf()
                ? takeArmedHalfFrameForSecondShot() : null;
        if (!enqueueJpegJob(() -> processHalfFrameAutoDouble(
                firstFrame, secondFrame, existingFirst, request))) {
            finishCaptureWithError(R.string.processing_failed, request.captureToken);
        }
    }

    private void processHalfFrameFirst(JpegFrame frame, CaptureRequest request) {
        Bitmap half = null;
        Bitmap thumbnail = null;
        try {
            boolean landscape = FilmProcessor.isLandscapeJpeg(
                    frame.bytes, frame.rotationDegrees);
            half = filmProcessor.processHalfFrameJpeg(
                    frame.bytes, frame.rotationDegrees, request.mirrorHorizontally,
                    request.style, request.preset, landscape, request.captureTimeMillis);
            final int width = half.getWidth();
            final int height = half.getHeight();
            byte[] jpegBytes = FilmProcessor.encodeJpeg(
                    half, FilmProcessor.HALF_FRAME_JPEG_QUALITY);
            thumbnail = createThumbnail(half);
            final Bitmap readyThumbnail = thumbnail;
            thumbnail = null;
            runOnUiThread(() -> onHalfFrameFirstReady(
                    jpegBytes, width, height, landscape, request.style,
                    readyThumbnail, request.captureToken));
        } catch (RuntimeException error) {
            Log.e(TAG, "Unable to process first half-frame", error);
            postCaptureError(R.string.processing_failed, request.captureToken);
        } finally {
            recycleBitmap(half);
            recycleBitmap(thumbnail);
        }
    }

    private void processHalfFrameAutoDouble(JpegFrame firstFrame, JpegFrame secondFrame,
                                            HalfFrameSession.Half existingFirst,
                                            CaptureRequest request) {
        Bitmap half = null;
        Bitmap diptych = null;
        Bitmap thumbnail = null;
        try {
            boolean landscape = existingFirst != null
                    ? existingFirst.isLandscape()
                    : FilmProcessor.isLandscapeJpeg(firstFrame.bytes, firstFrame.rotationDegrees);
            half = filmProcessor.processHalfFrameDoubleExposureJpeg(
                    firstFrame.bytes, firstFrame.rotationDegrees,
                    secondFrame.bytes, secondFrame.rotationDegrees,
                    request.mirrorHorizontally, request.preset, landscape);
            if (existingFirst == null) {
                final int width = half.getWidth();
                final int height = half.getHeight();
                byte[] jpegBytes = FilmProcessor.encodeJpeg(
                        half, FilmProcessor.HALF_FRAME_JPEG_QUALITY);
                thumbnail = createThumbnail(half);
                final Bitmap readyThumbnail = thumbnail;
                thumbnail = null;
                runOnUiThread(() -> onHalfFrameFirstReady(
                        jpegBytes, width, height, landscape, FilmStyle.HOLGA_2X,
                        readyThumbnail, request.captureToken));
                return;
            }
            HalfFrameLayout layout = HalfFrameLayout.forPreset(request.preset, landscape);
            diptych = filmProcessor.stitchHalfFrameDiptych(
                    existingFirst.getJpegBytes(), half, layout);
            String model = halfFrameExifModel(existingFirst.getStyle(), FilmStyle.HOLGA_2X);
            deliverProcessed(diptych, FilmStyle.HOLGA_2X.name(), model,
                    FilmStyle.HOLGA_2X, request, request.captureToken);
        } catch (IOException error) {
            Log.e(TAG, "Unable to save half-frame diptych", error);
            postCaptureError(R.string.save_failed, request.captureToken);
        } catch (RuntimeException error) {
            Log.e(TAG, "Unable to process half-frame double exposure", error);
            postCaptureError(R.string.processing_failed, request.captureToken);
        } finally {
            recycleBitmap(thumbnail);
            recycleBitmap(diptych);
            recycleBitmap(half);
        }
    }

    private void processHalfFrameSecond(JpegFrame frame, HalfFrameSession.Half firstHalf,
                                        CaptureRequest request) {
        Bitmap secondHalf = null;
        Bitmap diptych = null;
        try {
            if (firstHalf == null) {
                throw new IllegalStateException("Missing armed first half");
            }
            HalfFrameLayout layout = HalfFrameLayout.forPreset(
                    request.preset, firstHalf.isLandscape());
            secondHalf = filmProcessor.processHalfFrameJpeg(
                    frame.bytes, frame.rotationDegrees, request.mirrorHorizontally,
                    request.style, request.preset, firstHalf.isLandscape(),
                    request.captureTimeMillis);
            diptych = filmProcessor.stitchHalfFrameDiptych(
                    firstHalf.getJpegBytes(), secondHalf, layout);
            String model = halfFrameExifModel(firstHalf.getStyle(), request.style);
            deliverProcessed(diptych, request.style.name(), model,
                    request.style, request, request.captureToken);
        } catch (IOException error) {
            Log.e(TAG, "Unable to save half-frame diptych", error);
            postCaptureError(R.string.save_failed, request.captureToken);
        } catch (RuntimeException error) {
            Log.e(TAG, "Unable to process second half-frame", error);
            postCaptureError(R.string.processing_failed, request.captureToken);
        } finally {
            recycleBitmap(diptych);
            recycleBitmap(secondHalf);
        }
    }

    private void onHalfFrameFirstReady(byte[] jpegBytes, int width, int height,
                                       boolean landscape, FilmStyle style,
                                       Bitmap thumbnail, int captureToken) {
        if (isDestroyed() || captureToken != captureGeneration) {
            recycleBitmap(thumbnail);
            return;
        }
        halfFrameSession.armFirstHalf(jpegBytes, width, height, landscape, style);
        recycleBitmap(halfFrameThumbnail);
        halfFrameThumbnail = thumbnail;
        halfFramePreview.setImageBitmap(thumbnail);
        halfFrameChip.setVisibility(View.VISIBLE);
        updateFirePrompt();
        releaseCaptureLock(captureToken);
    }

    private HalfFrameSession.Half takeArmedHalfFrameForSecondShot() {
        HalfFrameSession.Half firstHalf = halfFrameSession.consumeFirstHalf();
        clearHalfFramePresentation();
        return firstHalf;
    }

    private void cancelHalfFrame(boolean showToast) {
        if (showToast && isCapturing) {
            return;
        }
        boolean hadArmedHalf = halfFrameSession.hasFirstHalf();
        halfFrameSession.clear();
        clearHalfFramePresentation();
        if (showToast && hadArmedHalf) {
            Toast.makeText(this, R.string.half_frame_canceled, Toast.LENGTH_SHORT).show();
        }
    }

    private void clearHalfFramePresentation() {
        recycleBitmap(halfFrameThumbnail);
        halfFrameThumbnail = null;
        if (halfFramePreview != null) {
            halfFramePreview.setImageDrawable(null);
        }
        if (halfFrameChip != null) {
            halfFrameChip.setVisibility(View.GONE);
        }
        updateFirePrompt();
    }

    private static String halfFrameExifModel(FilmStyle firstStyle, FilmStyle secondStyle) {
        if (firstStyle == secondStyle) {
            return "RetiredCam Half-Frame";
        }
        return "RetiredCam " + firstStyle.getHudName() + " + " + secondStyle.getHudName();
    }

    private void processCapturedJpeg(JpegFrame frame, CaptureRequest request) {
        Bitmap processed = null;
        try {
            processed = filmProcessor.processJpeg(
                    frame.bytes, frame.rotationDegrees, request.mirrorHorizontally,
                    request.style, request.preset, request.aspectRatio,
                    request.captureTimeMillis);
            deliverProcessed(processed, request.style, request);
        } catch (IOException error) {
            Log.e(TAG, "Unable to save photo", error);
            postCaptureError(R.string.save_failed, request.captureToken);
        } catch (RuntimeException error) {
            Log.e(TAG, "Unable to process photo", error);
            postCaptureError(R.string.processing_failed, request.captureToken);
        } finally {
            recycleBitmap(processed);
        }
    }

    private void processAutoDoubleJpeg(JpegFrame firstFrame, JpegFrame secondFrame,
                                       CaptureRequest request) {
        Bitmap processed = null;
        try {
            processed = filmProcessor.processDoubleExposureJpeg(
                    firstFrame.bytes, firstFrame.rotationDegrees,
                    secondFrame.bytes, secondFrame.rotationDegrees,
                    request.mirrorHorizontally, request.preset, request.aspectRatio);
            deliverProcessed(processed, FilmStyle.HOLGA_2X, request);
        } catch (IOException error) {
            Log.e(TAG, "Unable to save double exposure", error);
            postCaptureError(R.string.save_failed, request.captureToken);
        } catch (RuntimeException error) {
            Log.e(TAG, "Unable to process double exposure", error);
            postCaptureError(R.string.processing_failed, request.captureToken);
        } finally {
            recycleBitmap(processed);
        }
    }

    private void deliverProcessed(Bitmap processed, FilmStyle style, CaptureRequest request)
            throws IOException {
        deliverProcessed(processed, style.name(), style.getExifCameraModel(), style, request, 0);
    }

    private void deliverProcessed(Bitmap processed, String styleTag, String exifModel,
                                  FilmStyle style, CaptureRequest request,
                                  int releaseCaptureTokenAfterSave) throws IOException {
        if (request.intoRoll) {
            rollStore.saveFrame(processed, styleTag, request.captureTimeMillis,
                    exifModel, request.focalLengthMm);
            final int updatedCount = rollStore.count();
            runOnUiThread(() -> {
                if (releaseCaptureTokenAfterSave != 0) {
                    releaseCaptureLock(releaseCaptureTokenAfterSave);
                }
                onRollFrameSaved(updatedCount);
            });
            return;
        }
        MediaStoreSaver.saveTagged(getApplicationContext(), processed, styleTag,
                request.captureTimeMillis, exifModel, request.focalLengthMm);
        final Bitmap thumbnail = createThumbnail(processed);
        runOnUiThread(() -> {
            if (releaseCaptureTokenAfterSave != 0) {
                releaseCaptureLock(releaseCaptureTokenAfterSave);
            }
            onPhotoSaved(thumbnail, style);
        });
    }

    private static Bitmap createThumbnail(Bitmap source) {
        int width = Math.max(1, source.getWidth() / 4);
        int height = Math.max(1, source.getHeight() / 4);
        return Bitmap.createScaledBitmap(source, width, height, true);
    }

    private void applyPhotoSavedState(Bitmap newThumbnail, FilmStyle capturedStyle) {
        galleryThumbnailRefreshGeneration++;
        Bitmap oldThumbnail = thumbnailBitmap;
        thumbnailBitmap = newThumbnail;
        updateThumbnailDisplay();
        if (oldThumbnail != null && oldThumbnail != newThumbnail && !oldThumbnail.isRecycled()) {
            oldThumbnail.recycle();
        }
        frameCounter++;
        statePrefs.edit().putInt(KEY_FRAME_COUNTER, frameCounter).apply();
        updateFrameHud();
        markFirstShotSaved();
    }

    private void applyRollFrameSavedState(int updatedCount) {
        rollCount = updatedCount;
        frameCounter++;
        statePrefs.edit().putInt(KEY_FRAME_COUNTER, frameCounter).apply();
        updateFrameHud();
        markFirstShotSaved();
    }

    private void markFirstShotSaved() {
        if (hasFiredShot) {
            return;
        }
        hasFiredShot = true;
        statePrefs.edit().putBoolean(KEY_HAS_FIRED_SHOT, true).apply();
        updateFirePrompt();
    }

    private void onPhotoSaved(Bitmap newThumbnail, FilmStyle capturedStyle) {
        if (isDestroyed()) {
            recycleBitmap(newThumbnail);
            return;
        }
        applyPhotoSavedState(newThumbnail, capturedStyle);
        // The shutter lock was already released when the raw frame was handed to the queue.
        updateModeUi();
        updateShutterEnabled();
    }

    private void onRollFrameSaved(int updatedCount) {
        if (isDestroyed()) {
            return;
        }
        applyRollFrameSavedState(updatedCount);
        updateModeUi();
        if (rollCount >= RollStore.ROLL_CAPACITY) {
            developRoll(true);
        } else {
            updateShutterEnabled();
        }
    }

    private void hideStyleBadgeImmediately() {
        badgeToken++;
        if (pendingBadgeHide != null) {
            mainHandler.removeCallbacks(pendingBadgeHide);
            pendingBadgeHide = null;
        }
        if (styleBadge != null) {
            styleBadge.animate().cancel();
            styleBadge.setAlpha(0f);
            styleBadge.setVisibility(View.GONE);
        }
    }

    private void showStyleBadge(FilmStyle style) {
        final int token = ++badgeToken;
        if (pendingBadgeHide != null) {
            mainHandler.removeCallbacks(pendingBadgeHide);
            pendingBadgeHide = null;
        }
        // Cancel any running fade/scale and clear queued hides before starting a fresh notice.
        styleBadge.animate().cancel();
        styleBadge.setText(StyleResources.label(this, style));
        styleBadge.setVisibility(View.VISIBLE);
        styleBadge.setAlpha(0f);
        styleBadge.setScaleX(0.94f);
        styleBadge.setScaleY(0.94f);
        styleBadge.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(160L)
                .start();

        pendingBadgeHide = () -> {
            if (token != badgeToken || isDestroyed()) {
                return;
            }
            styleBadge.animate()
                    .alpha(0f)
                    .setDuration(BADGE_FADE_OUT_MS)
                    .withEndAction(() -> {
                        if (token == badgeToken && !isDestroyed()) {
                            styleBadge.setVisibility(View.GONE);
                        }
                    })
                    .start();
        };
        mainHandler.postDelayed(pendingBadgeHide, BADGE_VISIBLE_MS - BADGE_FADE_OUT_MS);
    }

    private void postCaptureError(int messageRes, int captureToken) {
        runOnUiThread(() -> finishCaptureWithError(messageRes, captureToken));
    }

    private void finishCaptureWithError(int messageRes, int captureToken) {
        if (isDestroyed()) {
            return;
        }
        Toast.makeText(this, messageRes, Toast.LENGTH_SHORT).show();
        releaseCaptureLock(captureToken);
    }

    private void requestReload() {
        if (rollExportInProgress) {
            return;
        }
        if (autoBurstController.isBurstInProgress()) {
            cancelPendingAutoBurst();
        }
        if (isCapturing) {
            return;
        }
        if (halfFrameSession.hasFirstHalf()) {
            cancelHalfFrame(true);
        }
        chamberManager.shuffle(random);
        revolverView.setChamberStyles(chamberManager.getChambers());
        revolverView.spinReload();
        soundHelper.playReload();
    }

    private void toggleShootingMode() {
        if (isCapturing || rollExportInProgress) {
            return;
        }
        rollMode = !rollMode;
        statePrefs.edit().putBoolean(KEY_ROLL_MODE, rollMode).apply();
        if (rollMode) {
            // Entering Film 12 mode must never leave a previously revealed style on screen.
            hideStyleBadgeImmediately();
        }
        rollCount = rollStore.count();
        updateModeUi();
        updateShutterEnabled();
    }

    private void updateModeUi() {
        modeToggleButton.setText(getString(rollMode ? R.string.hud_mode_roll : R.string.hud_mode_instant));
        modeToggleButton.setBackgroundResource(
                rollMode ? R.drawable.bg_control_accent : R.drawable.bg_control);
        modeToggleButton.setTextColor(getColor(rollMode ? R.color.accent : R.color.fg));

        boolean busy = isCapturing || rollExportInProgress;
        modeToggleButton.setEnabled(!busy);
        modeToggleButton.setAlpha(busy ? 0.45f : 1f);

        developButton.setVisibility(rollMode ? View.VISIBLE : View.GONE);
        boolean canDevelop = rollMode && !busy && rollCount > 0;
        developButton.setEnabled(canDevelop);
        developButton.setAlpha(canDevelop ? 1f : 0.45f);

        updateFrameHud();
        updateThumbnailDisplay();
    }

    private void updateThumbnailDisplay() {
        if (rollMode) {
            thumbnailButton.setImageDrawable(null);
            thumbnailButton.setScaleType(ImageView.ScaleType.CENTER_CROP);
            rollCounterBadge.setVisibility(View.VISIBLE);
            rollCounterBadge.setText(getString(R.string.roll_counter_format, rollCount));
            thumbnailButton.setContentDescription(getString(R.string.cd_roll_counter, rollCount));
        } else {
            rollCounterBadge.setVisibility(View.GONE);
            if (thumbnailBitmap != null && !thumbnailBitmap.isRecycled()) {
                thumbnailButton.setScaleType(ImageView.ScaleType.CENTER_CROP);
                thumbnailButton.setImageBitmap(thumbnailBitmap);
                thumbnailButton.setContentDescription(getString(R.string.cd_gallery));
            } else {
                thumbnailButton.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                thumbnailButton.setImageResource(R.drawable.ic_photo_placeholder);
                thumbnailButton.setContentDescription(getString(R.string.cd_thumbnail_placeholder));
            }
        }
    }

    private void developRoll(boolean automaticallyTriggered) {
        if (rollExportInProgress || isCapturing) {
            return;
        }
        rollCount = rollStore.count();
        if (rollCount <= 0) {
            if (!automaticallyTriggered) {
                Toast.makeText(this, R.string.roll_empty, Toast.LENGTH_SHORT).show();
            }
            updateModeUi();
            return;
        }

        rollExportInProgress = true;
        updateModeUi();
        updateShutterEnabled();
        Toast.makeText(this, automaticallyTriggered ? R.string.roll_full_developing : R.string.roll_developing,
                Toast.LENGTH_SHORT).show();

        try {
            processingExecutor.execute(() -> {
                try {
                    List<Uri> exported = rollStore.exportAllToMediaStore(getApplicationContext());
                    final int exportedCount = exported.size();
                    runOnUiThread(() -> onRollDeveloped(exportedCount));
                } catch (IOException | RuntimeException error) {
                    Log.e(TAG, "Unable to develop active roll", error);
                    runOnUiThread(this::onRollDevelopFailed);
                }
            });
        } catch (RejectedExecutionException error) {
            Log.w(TAG, "Develop queue rejected roll export", error);
            rollExportInProgress = false;
            updateModeUi();
            updateShutterEnabled();
            Toast.makeText(this, R.string.roll_develop_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void onRollDeveloped(int exportedCount) {
        if (isDestroyed()) {
            return;
        }
        rollExportInProgress = false;
        rollCount = rollStore.count();
        updateModeUi();
        updateShutterEnabled();
        if (exportedCount > 0) {
            Toast.makeText(this,
                    getResources().getQuantityString(R.plurals.roll_developed_toast, exportedCount, exportedCount),
                    Toast.LENGTH_SHORT).show();
            Intent intent = new Intent(this, GalleryActivity.class);
            intent.putExtra(GalleryActivity.EXTRA_DEVELOPED_COUNT, exportedCount);
            intent.putExtra(GalleryActivity.EXTRA_COLLAGE_PROMPT, true);
            launchGallery(intent);
        }
    }

    private void onRollDevelopFailed() {
        if (isDestroyed()) {
            return;
        }
        rollExportInProgress = false;
        rollCount = rollStore.count();
        updateModeUi();
        updateShutterEnabled();
        Toast.makeText(this, R.string.roll_develop_failed, Toast.LENGTH_SHORT).show();
    }

    private void openGallery() {
        if (rollExportInProgress) {
            return;
        }
        launchGallery(new Intent(this, GalleryActivity.class));
    }

    private void launchGallery(Intent intent) {
        if (galleryLauncher == null) {
            startActivity(intent);
            return;
        }
        try {
            galleryLauncher.launch(intent);
        } catch (ActivityNotFoundException error) {
            Log.w(TAG, "Unable to open gallery", error);
            Toast.makeText(this, R.string.gallery_open_failed, Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * Reloads the latest album photo into the main camera's thumbnail pocket after the gallery
     * reports that the newest image was deleted. Falls back to the placeholder when empty.
     */
    private void refreshLatestGalleryThumbnail() {
        if (processingExecutor == null || processingExecutor.isShutdown()) {
            return;
        }
        final int token = ++galleryThumbnailRefreshGeneration;
        final ContentResolver resolver = getContentResolver();
        try {
            processingExecutor.execute(() -> {
                Bitmap latest = null;
                try {
                    List<GalleryPhoto> latestPhotos = PhotoRepository.queryAlbum(resolver);
                    if (!latestPhotos.isEmpty()) {
                        latest = GalleryImageLoader.loadThumbnail(
                                resolver, latestPhotos.get(0).getUri());
                    }
                } catch (RuntimeException error) {
                    Log.w(TAG, "Unable to refresh gallery thumbnail", error);
                }
                final Bitmap result = latest;
                runOnUiThread(() -> {
                    if (isDestroyed() || token != galleryThumbnailRefreshGeneration) {
                        recycleBitmap(result);
                        return;
                    }
                    Bitmap oldThumbnail = thumbnailBitmap;
                    thumbnailBitmap = result;
                    updateThumbnailDisplay();
                    if (oldThumbnail != null && oldThumbnail != result
                            && !oldThumbnail.isRecycled()) {
                        oldThumbnail.recycle();
                    }
                });
            });
        } catch (RejectedExecutionException error) {
            Log.w(TAG, "Processing queue rejected thumbnail refresh", error);
        }
    }

    @Override
    protected void onDestroy() {
        activityResumed = false;
        captureGeneration++;
        halfFrameSession.clear();
        if (halfFramePreview != null) {
            halfFramePreview.setImageDrawable(null);
        }
        recycleBitmap(halfFrameThumbnail);
        halfFrameThumbnail = null;
        mainHandler.removeCallbacks(idleSleepRunnable);
        releaseScreenFlashForBackground();
        hideEvStepper();
        cancelPendingAutoBurst();
        if (guideDialog != null) {
            guideDialog.setOnDismissListener(null);
            if (guideDialog.isShowing()) {
                guideDialog.dismiss();
            }
            guideDialog = null;
        }
        badgeToken++;
        if (pendingBadgeHide != null) {
            mainHandler.removeCallbacks(pendingBadgeHide);
            pendingBadgeHide = null;
        }
        mainHandler.removeCallbacksAndMessages(null);
        if (shutterFlash != null) {
            shutterFlash.animate().cancel();
            shutterFlash.setVisibility(View.GONE);
        }
        if (styleBadge != null) {
            styleBadge.animate().cancel();
            styleBadge.setVisibility(View.GONE);
        }
        cancelZoomAnimation();
        if (zoomStateLiveData != null) {
            zoomStateLiveData.removeObservers(this);
            zoomStateLiveData = null;
        }
        if (cameraStateLiveData != null) {
            cameraStateLiveData.removeObservers(this);
            cameraStateLiveData = null;
        }
        zoomState = null;
        activeCamera = null;
        cameraControl = null;
        if (cameraProvider != null) {
            try {
                cameraProvider.unbindAll();
            } catch (RuntimeException error) {
                Log.w(TAG, "Camera unbind failed during destroy", error);
            }
            cameraProvider = null;
        }
        cameraBound = false;
        imageCapture = null;
        if (focusReticleView != null) {
            focusReticleView.clear();
        }
        if (previewView != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                previewView.setRenderEffect(null);
            }
            previewView.setLayerType(View.LAYER_TYPE_NONE, null);
        }
        previewRenderEffectCache = null;
        if (processingExecutor != null) {
            processingExecutor.shutdownNow();
        }
        if (soundHelper != null) {
            soundHelper.release();
        }
        if (thumbnailButton != null) {
            thumbnailButton.setImageDrawable(null);
        }
        if (thumbnailBitmap != null && !thumbnailBitmap.isRecycled()) {
            thumbnailBitmap.recycle();
            thumbnailBitmap = null;
        }
        super.onDestroy();
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private static final class PreviewRenderEffectCache {
        private final RenderEffect[] effects = new RenderEffect[FilmStyle.values().length];

        RenderEffect effectFor(FilmStyle style, ColorFilter filter) {
            int index = style.ordinal();
            RenderEffect effect = effects[index];
            if (effect == null) {
                effect = RenderEffect.createColorFilterEffect(filter);
                effects[index] = effect;
            }
            return effect;
        }
    }

    private static final class JpegFrame {
        final byte[] bytes;
        final int rotationDegrees;

        JpegFrame(byte[] bytes, int rotationDegrees) {
            this.bytes = bytes;
            this.rotationDegrees = rotationDegrees;
        }
    }

    private static final class CaptureRequest {
        final FilmStyle style;
        final boolean mirrorHorizontally;
        final boolean intoRoll;
        final long captureTimeMillis;
        final ResolutionPreset preset;
        final CameraAspectRatio aspectRatio;
        final int focalLengthMm;
        final int captureToken;
        final int chamberIndex;
        final int burstSessionId;

        CaptureRequest(FilmStyle style, boolean mirrorHorizontally, boolean intoRoll,
                       long captureTimeMillis, ResolutionPreset preset,
                       CameraAspectRatio aspectRatio, int focalLengthMm,
                       int captureToken, int chamberIndex, int burstSessionId) {
            this.style = style;
            this.mirrorHorizontally = mirrorHorizontally;
            this.intoRoll = intoRoll;
            this.captureTimeMillis = captureTimeMillis;
            this.preset = preset;
            this.aspectRatio = aspectRatio;
            this.focalLengthMm = focalLengthMm;
            this.captureToken = captureToken;
            this.chamberIndex = chamberIndex;
            this.burstSessionId = burstSessionId;
        }
    }
}
