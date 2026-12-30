package com.example.retiredcam.ui;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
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
import android.graphics.drawable.ColorDrawable;
import android.hardware.camera2.CameraCharacteristics;
import android.net.Uri;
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
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraControl;
import androidx.camera.core.CameraSelector;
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
import com.example.retiredcam.camera.MediaStoreSaver;
import com.example.retiredcam.camera.RollStore;
import com.example.retiredcam.logic.ChamberManager;
import com.example.retiredcam.logic.DoubleExposureState;
import com.example.retiredcam.logic.FilmStyle;
import com.example.retiredcam.logic.FlashController;
import com.example.retiredcam.logic.FocalLengthMapper;
import com.example.retiredcam.logic.ResolutionPreset;
import com.google.common.util.concurrent.ListenableFuture;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

/**
 * Retired Camera activity: permissions, CameraX binding, blind capture flow and UI orchestration.
 */
public class MainActivity extends AppCompatActivity {
    private static final String TAG = "RetiredCam";
    private static final long BADGE_VISIBLE_MS = 1500L;
    private static final long BADGE_FADE_OUT_MS = 180L;
    private static final long BLIND_DOUBLE_BURST_DELAY_MS = 380L;
    private static final long EV_STEPPER_COLLAPSE_DELAY_MS = 2500L;
    private static final long SCREEN_FLASH_FADE_IN_MS = 60L;
    private static final long SCREEN_FLASH_COMPLETION_DELAY_MS = 120L;
    private static final long SCREEN_FLASH_FADE_OUT_MS = 120L;
    private static final long SCREEN_FLASH_MIN_TIMEOUT_MS = 800L;
    private static final long SCREEN_FLASH_MAX_TIMEOUT_MS = 3000L;
    private static final int BLIND_NEUTRAL_FOCAL_MM = 28;
    private static final float DOUBLE_GHOST_ALPHA = 0.42f;
    private static final float SECOND_BURST_FLASH_ALPHA = 0.58f;
    private static final String STATE_PREFS = ResolutionPreset.PREFS_NAME;
    private static final String KEY_FRAME_COUNTER = "frame_counter";
    private static final String KEY_ROLL_MODE = "roll_mode";
    private static final String KEY_HAS_FIRED_SHOT = "has_fired_shot";
    private static final String KEY_HAS_SEEN_GUIDE = "has_seen_guide";
    private static final String KEY_GUIDE_REOPEN_PENDING = "guide_reopen_pending";
    private static final float HERO_VISIBLE_FRACTION = 0.55f;
    private static final float HERO_BOTTOM_INSET_CLEARANCE_DP = 4f;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private final ChamberManager chamberManager = new ChamberManager();

    private View rootView;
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
    private ImageView thumbnailButton;
    private TextView hudResolution;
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
    private TextView blindModeLabel;
    private TextView liveModeLabel;
    private View liveModeToggle;
    private View shoulderReloadButton;
    private ImageView doubleExposureGhost;
    private PreviewVignetteView previewVignette;
    private FocusReticleView focusReticleView;
    private RevolverCylinderView revolverView;

    private final Paint previewFilterPaint = new Paint();
    private final Runnable evStepperCollapseRunnable = this::hideEvStepper;
    private final ColorFilter[] previewFilters = new ColorFilter[FilmStyle.values().length];
    private final DoubleExposureState doubleExposureState = new DoubleExposureState();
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
    private boolean liveMode = true;
    private boolean screenFlashPulseActive;
    private Runnable pendingScreenFlashComplete;
    private Runnable pendingScreenFlashSafety;
    private Bitmap pendingDoubleExposure;
    private Bitmap burstIntermediateRaw;
    private Runnable burstSecondShotRunnable;
    private ObjectAnimator firePromptPulseAnimator;
    private volatile int liveDoubleSessionToken;

    private SharedPreferences statePrefs;
    private RollStore rollStore;
    private int frameCounter;
    private int rollCount;
    private boolean rollMode;
    private boolean hasFiredShot;
    private int heroBottomInsetPx;
    private boolean rollExportInProgress;
    private SoundHelper soundHelper;
    private FilmProcessor filmProcessor;
    private ExecutorService processingExecutor;
    private ActivityResultLauncher<String> cameraPermissionLauncher;

    private ProcessCameraProvider cameraProvider;
    private ImageCapture imageCapture;
    private Camera activeCamera;
    private CameraControl cameraControl;
    private LiveData<ZoomState> zoomStateLiveData;
    private ZoomState zoomState;
    private boolean cameraBound;
    private boolean cameraBindingInProgress;
    private int lensFacing = CameraSelector.LENS_FACING_BACK;
    private boolean hasFlashUnit;
    private boolean exposureSupported;
    private Range<Integer> exposureRange;
    private float exposureStep;
    private int exposureIndex;
    private int zoomRequestGeneration;
    private float nativeEquivalentFocalMm = FocalLengthMapper.FALLBACK_NATIVE_EQUIVALENT_MM;
    private int currentFocalLengthMm = Math.round(FocalLengthMapper.FALLBACK_NATIVE_EQUIVALENT_MM);
    private boolean manualFocalOverride;
    private float currentZoomRatio = 1.0f;
    private boolean isCapturing;
    private int captureGeneration;
    private boolean permissionRequestedThisSession;
    private boolean permissionPanelVisible;

    private Bitmap thumbnailBitmap;
    private int badgeToken;
    private Runnable pendingBadgeHide;

    private ResolutionPreset resolutionPreset = ResolutionPreset.P480;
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
        setContentView(R.layout.activity_main);

        bindViews();
        applySystemBarInsets();
        configureViews();
        statePrefs = getSharedPreferences(STATE_PREFS, MODE_PRIVATE);
        rollStore = new RollStore(this);
        frameCounter = statePrefs.getInt(KEY_FRAME_COUNTER, 0);
        hasFiredShot = statePrefs.getBoolean(KEY_HAS_FIRED_SHOT, frameCounter > 0);
        rollMode = statePrefs.getBoolean(KEY_ROLL_MODE, false);
        rollCount = rollStore.count();
        resolutionPreset = ResolutionPreset.fromStoredName(
                statePrefs.getString(ResolutionPreset.PREF_KEY, null));
        updateResolutionUi();
        updateFrameHud();
        updateExposureUi();
        updateZoomUi();
        updateModeUi();
        updateFirePrompt();
        soundHelper = new SoundHelper();
        // v2.6 double exposure is session-only; remove any orphaned legacy disk cache first.
        FilmProcessor.deleteLegacyCache(getCacheDir());
        filmProcessor = new FilmProcessor();
        processingExecutor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "RetiredCam-Process");
            thread.setDaemon(true);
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
        if (!deferCameraUntilGuideDismissed) {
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
        updateShutterEnabled();
        updateFrontFlashAimingState();
    }

    @Override
    protected void onPause() {
        super.onPause();
        hideEvStepper();
        releaseScreenFlashForBackground();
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
                onShutterPressed();
            }
            // Consume both down and up (including repeats) so hardware shutter keys never change volume.
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private void bindViews() {
        rootView = findViewById(R.id.root);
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
        doubleExposureGhost = findViewById(R.id.doubleExposureGhost);
        previewVignette = findViewById(R.id.previewVignette);
        liveModeToggle = findViewById(R.id.liveModeToggle);
        blindModeLabel = findViewById(R.id.blindModeLabel);
        liveModeLabel = findViewById(R.id.liveModeLabel);
        shoulderReloadButton = findViewById(R.id.shoulderReloadButton);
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
        findViewById(R.id.thumbnailContainer).setClipToOutline(true);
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
        shoulderReloadButton.setOnClickListener(v -> requestReload());
        thumbnailButton.setOnClickListener(v -> openGallery());
        permissionAction.setOnClickListener(v -> onPermissionActionClicked());
        hudExposure.setOnClickListener(v -> toggleEvStepper());
        hudZoom.setOnClickListener(v -> cycleZoom());
        evStepMinus.setOnClickListener(v -> adjustExposure(-1));
        evStepPlus.setOnClickListener(v -> adjustExposure(1));
        focusReticleView.setOnFocusTapListener(this::handleTapToFocus);
        modeToggleButton.setOnClickListener(v -> toggleShootingMode());
        developButton.setOnClickListener(v -> developRoll(false));
        liveModeToggle.setOnClickListener(v -> toggleLiveMode());

        revolverView.setChamberStyles(chamberManager.getChambers());
        revolverView.setLiveMode(true);
        liveMode = true;
        updateLiveModeUi();
        configureHeroCylinderLayout();

        revolverView.setOnCylinderListener(new RevolverCylinderView.OnCylinderListener() {
            @Override
            public void onTick() {
                soundHelper.playTick();
            }

            @Override
            public void onChamberSelected(int chamberIndex) {
                cancelPendingDoubleExposure();
                chamberManager.setChamber(chamberIndex);
                updateLivePreview();
                updateFirePrompt();
                if (liveMode) {
                    applyFocalForCurrentMode();
                }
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
                cancelPendingDoubleExposure();
            }
        });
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

    private void toggleLiveMode() {
        cancelPendingDoubleExposure();
        liveMode = revolverView.toggleLiveMode();
        updateLiveModeUi();
        updateLivePreview();
        updateFirePrompt();
        applyFocalForCurrentMode();
        updateZoomUi();
    }

    private void updateLiveModeUi() {
        int activeColor = getColor(R.color.fg);
        int inactiveColor = getColor(R.color.mode_inactive);
        blindModeLabel.setTextColor(liveMode ? inactiveColor : activeColor);
        liveModeLabel.setTextColor(liveMode ? activeColor : inactiveColor);
        blindModeLabel.setBackgroundResource(liveMode ? 0 : R.drawable.bg_segment_active);
        liveModeLabel.setBackgroundResource(liveMode ? R.drawable.bg_segment_active : 0);
        blindModeLabel.setSelected(!liveMode);
        liveModeLabel.setSelected(liveMode);
    }

    private void updateResolutionUi() {
        if (hudResolution == null) {
            return;
        }
        hudResolution.setText(resolutionPreset.getLabel());
    }

    private void cycleResolutionPreset() {
        if (isCapturing || cameraBindingInProgress || rollExportInProgress) {
            return;
        }
        cancelPendingDoubleExposure();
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
            if (deferCameraUntilGuideDismissed) {
                deferCameraUntilGuideDismissed = false;
                startCameraOrRequestPermission();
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
        if (!liveMode) {
            previewFilterPaint.setColorFilter(null);
            previewView.setLayerType(View.LAYER_TYPE_NONE, null);
            previewVignette.setVisibility(View.GONE);
            return;
        }
        previewFilterPaint.setColorFilter(previewFilterFor(style));
        previewView.setLayerType(View.LAYER_TYPE_HARDWARE, previewFilterPaint);
        previewVignette.setVisibility(View.VISIBLE);
        previewVignette.setAlpha(vignetteAlphaFor(style));
        // The double-exposure ghost is driven only by the in-memory pending exposure bitmap.
    }

    private ColorFilter previewFilterFor(FilmStyle style) {
        int index = style.ordinal();
        if (previewFilters[index] != null) {
            return previewFilters[index];
        }
        float rGain;
        float gGain;
        float bGain;
        float saturation;
        float contrast;
        float liftR;
        float liftG;
        float liftB;
        switch (style) {
            case GR_IIIX:
                rGain = 1.00f; gGain = 1.00f; bGain = 1.00f;
                saturation = 0.00f; contrast = 1.56f;
                liftR = 0.000f; liftG = 0.000f; liftB = 0.000f;
                break;
            case CONTAX_T2:
                rGain = 1.08f; gGain = 1.00f; bGain = 0.86f;
                saturation = 1.08f; contrast = 1.08f;
                liftR = 0.050f; liftG = 0.044f; liftB = 0.038f;
                break;
            case MJU_II:
                rGain = 1.03f; gGain = 1.02f; bGain = 0.98f;
                saturation = 1.10f; contrast = 1.18f;
                liftR = 0.015f; liftG = 0.035f; liftB = 0.028f;
                break;
            case CINE_800T:
                rGain = 1.03f; gGain = 1.00f; bGain = 0.92f;
                saturation = 1.08f; contrast = 1.15f;
                liftR = 0.000f; liftG = 0.025f; liftB = 0.045f;
                break;
            case CCD_2005:
                rGain = 1.07f; gGain = 1.01f; bGain = 1.06f;
                saturation = 1.32f; contrast = 1.22f;
                liftR = 0.010f; liftG = 0.020f; liftB = 0.035f;
                break;
            case HOLGA_2X:
            default:
                rGain = 1.10f; gGain = 1.02f; bGain = 0.88f;
                saturation = 1.38f; contrast = 1.16f;
                liftR = 0.015f; liftG = 0.015f; liftB = 0.005f;
                break;
        }
        float lr = 0.213f;
        float lg = 0.715f;
        float lb = 0.072f;
        float a = lr * (1f - saturation);
        float b = lg * (1f - saturation);
        float c = lb * (1f - saturation);
        float baseOffset = 128f * (1f - contrast);
        float[] matrix = {
                contrast * rGain * (a + saturation), contrast * rGain * b, contrast * rGain * c, 0f,
                baseOffset + liftR * 255f,
                contrast * gGain * a, contrast * gGain * (b + saturation), contrast * gGain * c, 0f,
                baseOffset + liftG * 255f,
                contrast * bGain * a, contrast * bGain * b, contrast * bGain * (c + saturation), 0f,
                baseOffset + liftB * 255f,
                0f, 0f, 0f, 1f, 0f
        };
        ColorFilter filter = new ColorMatrixColorFilter(new ColorMatrix(matrix));
        previewFilters[index] = filter;
        return filter;
    }

    private static float vignetteAlphaFor(FilmStyle style) {
        switch (style) {
            case GR_IIIX:
                return 0.55f;
            case CONTAX_T2:
                return 0.42f;
            case MJU_II:
                return 0.68f;
            case CINE_800T:
                return 0.62f;
            case CCD_2005:
                return 0.38f;
            case HOLGA_2X:
            default:
                return 1.0f;
        }
    }

    private void showDoubleExposureGhost(Bitmap rawExposure) {
        if (doubleExposureGhost == null) {
            return;
        }
        doubleExposureGhost.animate().cancel();
        doubleExposureGhost.setImageBitmap(rawExposure);
        doubleExposureGhost.setAlpha(0.22f);
        doubleExposureGhost.setVisibility(View.VISIBLE);
        doubleExposureGhost.animate()
                .alpha(DOUBLE_GHOST_ALPHA)
                .setDuration(170L)
                .start();
    }

    private void clearDoubleExposureGhostView() {
        if (doubleExposureGhost == null) {
            return;
        }
        doubleExposureGhost.animate().cancel();
        doubleExposureGhost.setImageDrawable(null);
        doubleExposureGhost.setVisibility(View.GONE);
        doubleExposureGhost.setAlpha(DOUBLE_GHOST_ALPHA);
    }

    private void updateFirePrompt() {
        if (firePromptText == null || fireArrow == null) {
            return;
        }
        if (doubleExposureState.hasPendingFirstExposure()) {
            firePromptText.setText(R.string.fire_prompt_double_half);
            fireArrow.setVisibility(View.VISIBLE);
            startDoubleExposureFirePromptPulse();
            return;
        }
        stopDoubleExposureFirePromptPulse();
        if (!hasFiredShot) {
            firePromptText.setText(R.string.fire_prompt);
            fireArrow.setVisibility(View.VISIBLE);
            return;
        }
        fireArrow.setVisibility(View.GONE);
        if (!liveMode) {
            firePromptText.setText(R.string.fire_preset_blind);
            return;
        }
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

    private void armDoubleExposureFirePrompt() {
        updateFirePrompt();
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

    private void restoreNormalFirePrompt() {
        updateFirePrompt();
    }

    /**
     * Cancels a pending LIVE 2x first exposure and invalidates any in-flight LIVE double capture.
     * The ghost overlay and fire prompt are restored immediately.
     */
    private void cancelPendingDoubleExposure() {
        liveDoubleSessionToken++;
        doubleExposureState.clear();
        Bitmap pending = pendingDoubleExposure;
        pendingDoubleExposure = null;
        clearDoubleExposureGhostView();
        recycleBitmap(pending);
        restoreNormalFirePrompt();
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
            focusReticleView.clear();
            boolean openSettings = permissionRequestedThisSession
                    && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA);
            permissionAction.setText(openSettings
                    ? R.string.permission_open_settings
                    : R.string.permission_retry);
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
            if (isDestroyed()) {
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
        ResolutionSelector previewSelector = createResolutionSelector(ResolutionPreset.P1080);
        ResolutionSelector captureSelector = createResolutionSelector(resolutionPreset);
        int targetRotation = currentDisplayRotation();

        cameraProvider.unbindAll();
        clearCameraReferences();

        boolean bound = tryBindUseCases(
                lensFacing, previewSelector, captureSelector, targetRotation);
        if (!bound && lensFacing == CameraSelector.LENS_FACING_FRONT) {
            Toast.makeText(this, R.string.front_camera_unavailable, Toast.LENGTH_SHORT).show();
            lensFacing = CameraSelector.LENS_FACING_BACK;
            updateLensUi();
            bound = tryBindUseCases(
                    lensFacing, previewSelector, captureSelector, targetRotation);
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
        if (zoomStateLiveData != null) {
            zoomStateLiveData.removeObservers(this);
            zoomStateLiveData = null;
        }
        zoomState = null;
        activeCamera = null;
        cameraControl = null;
        cameraBound = false;
        imageCapture = null;
        hasFlashUnit = false;
        exposureSupported = false;
        exposureRange = null;
        exposureStep = 0f;
        exposureIndex = 0;
        zoomRequestGeneration++;
        nativeEquivalentFocalMm = FocalLengthMapper.FALLBACK_NATIVE_EQUIVALENT_MM;
        currentFocalLengthMm = Math.round(FocalLengthMapper.FALLBACK_NATIVE_EQUIVALENT_MM);
        manualFocalOverride = false;
        currentZoomRatio = 1.0f;
    }

    private ResolutionSelector createResolutionSelector(ResolutionPreset preset) {
        return new ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(new ResolutionStrategy(
                        new Size(preset.getLandscapeWidth(), preset.getLandscapeHeight()),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                .build();
    }

    private boolean tryBindUseCases(int facing, ResolutionSelector previewSelector,
                                    ResolutionSelector captureSelector, int targetRotation) {
        if (cameraProvider == null) {
            return false;
        }
        Preview preview = new Preview.Builder()
                .setResolutionSelector(previewSelector)
                .setTargetRotation(targetRotation)
                .build();
        preview.setSurfaceProvider(previewView.getSurfaceProvider());

        ImageCapture capture = new ImageCapture.Builder()
                .setResolutionSelector(captureSelector)
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .setTargetRotation(targetRotation)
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
            observeZoom(camera);
            cameraBound = true;
            applyFocalForCurrentMode();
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
            }
            updateZoomUi();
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

    private boolean isStaleZoomRequest(CameraControl control, int requestId) {
        return isDestroyed() || cameraControl != control || requestId != zoomRequestGeneration;
    }

    private void applyFocalForCurrentMode() {
        if (liveMode) {
            manualFocalOverride = false;
            applyFocalLength(chamberManager.getCurrentStyle().getNativeFocalLengthMm(), false);
        } else {
            applyBlindNeutralFocal();
        }
    }

    private void applyBlindNeutralFocal() {
        manualFocalOverride = false;
        applyFocalLength(BLIND_NEUTRAL_FOCAL_MM, false);
    }

    private void applyFocalLength(int targetFocalMm, boolean manualOverride) {
        final CameraControl control = cameraControl;
        final ZoomState state = currentZoomState();
        if (control == null || !isZoomSupported(state)) {
            manualFocalOverride = false;
            currentZoomRatio = state == null ? 1.0f : state.getZoomRatio();
            currentFocalLengthMm = FocalLengthMapper.effectiveFocalLengthMm(
                    nativeEquivalentFocalMm, currentZoomRatio);
            updateZoomUi();
            return;
        }
        float minZoom = state.getMinZoomRatio();
        float maxZoom = state.getMaxZoomRatio();
        float targetRatio = FocalLengthMapper.zoomRatioForFocalLength(
                targetFocalMm, nativeEquivalentFocalMm, minZoom, maxZoom);
        int targetFocal = FocalLengthMapper.effectiveFocalLengthMm(
                nativeEquivalentFocalMm, targetRatio);
        float previousRatio = state.getZoomRatio();
        int previousFocal = currentFocalLengthMm;
        boolean previousManual = manualFocalOverride;

        currentZoomRatio = targetRatio;
        currentFocalLengthMm = targetFocal;
        manualFocalOverride = manualOverride;
        if (Math.abs(targetRatio - previousRatio) < 0.001f) {
            currentZoomRatio = previousRatio;
            updateZoomUi();
            return;
        }
        final int requestId = ++zoomRequestGeneration;
        try {
            ListenableFuture<Void> zoomFuture = control.setZoomRatio(targetRatio);
            updateZoomUi();
            zoomFuture.addListener(() -> {
                try {
                    zoomFuture.get();
                    if (isStaleZoomRequest(control, requestId)) {
                        return;
                    }
                    currentZoomRatio = targetRatio;
                    currentFocalLengthMm = targetFocal;
                    manualFocalOverride = manualOverride;
                    updateZoomUi();
                    if (soundHelper != null) {
                        soundHelper.playLensWhir();
                    }
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                    onZoomRequestFailed(control, requestId, targetRatio, previousRatio,
                            previousFocal, previousManual, error);
                } catch (ExecutionException | CancellationException error) {
                    onZoomRequestFailed(control, requestId, targetRatio, previousRatio,
                            previousFocal, previousManual, error);
                }
            }, ContextCompat.getMainExecutor(this));
        } catch (RuntimeException error) {
            onZoomRequestFailed(control, requestId, targetRatio, previousRatio,
                    previousFocal, previousManual, error);
        }
    }

    private void onZoomRequestFailed(
            CameraControl control, int requestId, float requestedRatio, float previousRatio,
            int previousFocal, boolean previousManual, Exception error) {
        if (isStaleZoomRequest(control, requestId)) {
            return;
        }
        ZoomState state = currentZoomState();
        float reportedRatio = state == null ? previousRatio : state.getZoomRatio();
        // CameraX updates ZoomState optimistically, so a failed future can leave it at the
        // requested target. In that case restore the actual ratio held before the request.
        boolean rollback = Math.abs(reportedRatio - requestedRatio) < 0.001f;
        currentZoomRatio = rollback ? previousRatio : reportedRatio;
        currentFocalLengthMm = rollback ? previousFocal
                : FocalLengthMapper.effectiveFocalLengthMm(nativeEquivalentFocalMm, currentZoomRatio);
        manualFocalOverride = previousManual;
        updateZoomUi();
        Log.w(TAG, "Unable to set zoom ratio", error);
        Toast.makeText(this, R.string.zoom_unavailable, Toast.LENGTH_SHORT).show();
    }

    private void cycleZoom() {
        final CameraControl control = cameraControl;
        final ZoomState state = currentZoomState();
        if (control == null || !isZoomSupported(state)) {
            Toast.makeText(this, R.string.zoom_unavailable, Toast.LENGTH_SHORT).show();
            return;
        }
        int baseFocalMm = liveMode
                ? chamberManager.getCurrentStyle().getNativeFocalLengthMm()
                : BLIND_NEUTRAL_FOCAL_MM;
        int[] options = FocalLengthMapper.buildManualFocalCycle(
                baseFocalMm, nativeEquivalentFocalMm,
                state.getMinZoomRatio(), state.getMaxZoomRatio());
        if (options.length == 0) {
            Toast.makeText(this, R.string.zoom_unavailable, Toast.LENGTH_SHORT).show();
            return;
        }
        int nextFocal = options[0];
        for (int i = 0; i < options.length; i++) {
            if (options[i] == currentFocalLengthMm) {
                nextFocal = options[(i + 1) % options.length];
                break;
            }
        }
        boolean manual = liveMode && nextFocal != baseFocalMm;
        applyFocalLength(nextFocal, manual);
    }

    private String formatFocalHud(int focalMm, boolean overridden) {
        return focalMm + "MM" + (overridden ? "*" : "");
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
        if (!available) {
            hudZoom.setText(formatFocalHud(
                    Math.round(FocalLengthMapper.FALLBACK_NATIVE_EQUIVALENT_MM), false));
            hudZoom.setAlpha(0.35f);
            return;
        }
        int nativeCameraFocal = liveMode
                ? chamberManager.getCurrentStyle().getNativeFocalLengthMm()
                : BLIND_NEUTRAL_FOCAL_MM;
        boolean overridden = liveMode && manualFocalOverride
                && currentFocalLengthMm != nativeCameraFocal;
        hudZoom.setText(formatFocalHud(currentFocalLengthMm, overridden));
        hudZoom.setAlpha(1f);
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
        if (isCapturing || cameraBindingInProgress || rollExportInProgress) {
            return;
        }
        cancelPendingDoubleExposure();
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
                && !permissionPanelVisible && !rollExportInProgress;
        revolverView.setShutterEnabled(canShoot);
    }

    private void onShutterPressed() {
        if (isCapturing || rollExportInProgress) {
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

        final int selectedChamber = revolverView.settleNow();
        chamberManager.setChamber(selectedChamber);
        final FilmStyle capturedStyle = chamberManager.getCurrentStyle();
        if (doubleExposureState.hasPendingFirstExposure()
                && (pendingDoubleExposure == null || pendingDoubleExposure.isRecycled())) {
            cancelPendingDoubleExposure();
        }
        final boolean liveAtTrigger = liveMode;
        final DoubleExposureState.Plan plan = doubleExposureState.planFor(liveAtTrigger, capturedStyle);
        final boolean mirror = lensFacing == CameraSelector.LENS_FACING_FRONT;
        final boolean intoRoll = rollMode;
        final long captureTimeMillis = System.currentTimeMillis();
        final ResolutionPreset capturePreset = resolutionPreset;
        final int capturedFocalLengthMm = currentFocalLengthMm;
        final int captureToken = ++captureGeneration;
        if (intoRoll) {
            hideStyleBadgeImmediately();
        }

        if (plan == DoubleExposureState.Plan.LIVE_SECOND) {
            // Snapshot the armed first exposure for the worker; the visible pending bitmap may be
            // cancelled/recycled independently if the user spins or changes a control mid-capture.
            final Bitmap firstSnapshot;
            try {
                firstSnapshot = pendingDoubleExposure.copy(Bitmap.Config.ARGB_8888, false);
            } catch (RuntimeException error) {
                Log.e(TAG, "Unable to snapshot first double exposure", error);
                Toast.makeText(this, R.string.processing_failed, Toast.LENGTH_SHORT).show();
                return;
            }
            if (firstSnapshot == null) {
                Toast.makeText(this, R.string.processing_failed, Toast.LENGTH_SHORT).show();
                return;
            }
            final int chamberIndex = selectedChamber;
            final int sessionToken = liveDoubleSessionToken;
            isCapturing = true;
            playShutterFeedback();
            updateShutterEnabled();
            updateModeUi();
            try {
                capture.takePicture(ContextCompat.getMainExecutor(this),
                        new ImageCapture.OnImageCapturedCallback() {
                            @Override
                            public void onCaptureSuccess(@NonNull ImageProxy image) {
                                // The second 2x frame keeps the shutter locked until its blend and
                                // commit finish so a new tap cannot reuse the armed pair.
                                if (!enqueueImageProcessing(image, () -> processLiveDoubleSecond(
                                        image, firstSnapshot, sessionToken, mirror, intoRoll,
                                        captureTimeMillis, capturePreset, chamberIndex,
                                        capturedFocalLengthMm, captureToken))) {
                                    recycleBitmap(firstSnapshot);
                                    finishCaptureWithError(R.string.processing_failed, captureToken);
                                }
                            }

                            @Override
                            public void onError(@NonNull ImageCaptureException exception) {
                                recycleBitmap(firstSnapshot);
                                Log.e(TAG, "Second double-exposure capture failed", exception);
                                finishCaptureWithError(R.string.capture_failed, captureToken);
                            }
                        });
            } catch (RuntimeException error) {
                recycleBitmap(firstSnapshot);
                Log.e(TAG, "Unable to start second double-exposure capture", error);
                finishCaptureWithError(R.string.capture_failed, captureToken);
            }
            return;
        }

        if (plan == DoubleExposureState.Plan.LIVE_FIRST) {
            // Exposure 1/2 is held in memory only: no save, no advance, no spent primer yet.
            final int sessionToken = liveDoubleSessionToken;
            isCapturing = true;
            playShutterFeedback();
            updateShutterEnabled();
            updateModeUi();
            try {
                capture.takePicture(ContextCompat.getMainExecutor(this),
                        new ImageCapture.OnImageCapturedCallback() {
                            @Override
                            public void onCaptureSuccess(@NonNull ImageProxy image) {
                                if (!enqueueImageProcessing(image, () -> processLiveDoubleFirst(
                                        image, sessionToken, captureToken, mirror, capturePreset))) {
                                    finishCaptureWithError(
                                            R.string.processing_failed, captureToken);
                                }
                            }

                            @Override
                            public void onError(@NonNull ImageCaptureException exception) {
                                Log.e(TAG, "First double-exposure capture failed", exception);
                                finishCaptureWithError(R.string.capture_failed, captureToken);
                            }
                        });
            } catch (RuntimeException error) {
                Log.e(TAG, "Unable to start first double-exposure capture", error);
                finishCaptureWithError(R.string.capture_failed, captureToken);
            }
            return;
        }

        // BLIND double-burst and all single-exposure styles expose/advance mechanically at trigger.
        chamberManager.markCurrentSpent();
        revolverView.markChamberSpent(selectedChamber);
        isCapturing = true;
        playShutterFeedback();
        updateShutterEnabled();
        updateModeUi();

        if (plan == DoubleExposureState.Plan.BLIND_BURST) {
            // The user cannot see that 2x is armed, so one tap drives a locked rapid double-burst.
            int blindJump = chamberManager.advanceBlind(random);
            revolverView.advanceByChambers(blindJump);
            try {
                capture.takePicture(ContextCompat.getMainExecutor(this),
                        new ImageCapture.OnImageCapturedCallback() {
                            @Override
                            public void onCaptureSuccess(@NonNull ImageProxy image) {
                                if (!enqueueImageProcessing(image, () -> processBlindBurstFirst(
                                        image, mirror, intoRoll, captureTimeMillis,
                                        capturePreset, capturedFocalLengthMm, captureToken))) {
                                    finishCaptureWithError(
                                            R.string.processing_failed, captureToken);
                                }
                            }

                            @Override
                            public void onError(@NonNull ImageCaptureException exception) {
                                Log.e(TAG, "BLIND double-burst frame 1 failed", exception);
                                finishCaptureWithError(R.string.capture_failed, captureToken);
                            }
                        });
            } catch (RuntimeException error) {
                Log.e(TAG, "Unable to start BLIND double-burst frame 1", error);
                finishCaptureWithError(R.string.capture_failed, captureToken);
            }
            return;
        }

        // Instant mechanical advance before any file callback: LIVE steps +1, BLIND jumps 2-5.
        if (liveAtTrigger) {
            chamberManager.advance();
            revolverView.advanceOneChamber();
        } else {
            int blindJump = chamberManager.advanceBlind(random);
            revolverView.advanceByChambers(blindJump);
        }

        try {
            capture.takePicture(ContextCompat.getMainExecutor(this),
                    new ImageCapture.OnImageCapturedCallback() {
                        @Override
                        public void onCaptureSuccess(@NonNull ImageProxy image) {
                            releaseCaptureLock(captureToken);
                            if (!enqueueImageProcessing(image, () -> processCapturedImage(
                                    image, capturedStyle, mirror, intoRoll, captureTimeMillis,
                                    capturePreset, capturedFocalLengthMm, captureToken))) {
                                finishCaptureWithError(R.string.processing_failed, captureToken);
                            }
                        }

                        @Override
                        public void onError(@NonNull ImageCaptureException exception) {
                            Log.e(TAG, "ImageCapture failed", exception);
                            finishCaptureWithError(R.string.capture_failed, captureToken);
                        }
                    });
        } catch (RuntimeException error) {
            Log.e(TAG, "Unable to start capture", error);
            finishCaptureWithError(R.string.capture_failed, captureToken);
        }
    }

    private void releaseCaptureLock(int captureToken) {
        if (captureToken != captureGeneration || !isCapturing) {
            return;
        }
        isCapturing = false;
        updateModeUi();
        updateShutterEnabled();
    }

    private boolean enqueueImageProcessing(ImageProxy image, Runnable work) {
        if (processingExecutor != null && !processingExecutor.isShutdown()) {
            try {
                processingExecutor.execute(work);
                return true;
            } catch (RejectedExecutionException error) {
                Log.w(TAG, "Processing queue rejected image", error);
            }
        }
        closeImageProxy(image);
        return false;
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
            return;
        }
        shutterFlash.animate().cancel();
        shutterFlash.setAlpha(0f);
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
                            .start();
                })
                .start();
    }

    /**
     * Converts and normalizes one camera frame on the processing executor, always closing the
     * ImageProxy and recycling the temporary source bitmap. The returned raw exposure is owned by
     * the caller.
     */
    private Bitmap decodeNormalizedExposure(ImageProxy image, boolean mirrorHorizontally,
                                            ResolutionPreset preset) {
        Bitmap source = null;
        try {
            int rotationDegrees = image.getImageInfo().getRotationDegrees();
            source = convertImageProxyToBitmap(image);
            return filmProcessor.normalizeRaw(source, rotationDegrees, mirrorHorizontally, preset);
        } finally {
            try {
                image.close();
            } catch (RuntimeException error) {
                Log.w(TAG, "ImageProxy close failed", error);
            }
            recycleBitmap(source);
        }
    }

    /**
     * LIVE exposure 1/2 worker: keep the normalized raw frame in memory for the composition ghost
     * and for the final blend when exposure 2 arrives.
     */
    private void processLiveDoubleFirst(ImageProxy image, int sessionToken, int captureToken,
                                        boolean mirrorHorizontally, ResolutionPreset capturePreset) {
        final Bitmap raw;
        try {
            raw = decodeNormalizedExposure(image, mirrorHorizontally, capturePreset);
        } catch (RuntimeException error) {
            Log.e(TAG, "Unable to develop first double exposure", error);
            postCaptureError(R.string.capture_failed, captureToken);
            return;
        }
        runOnUiThread(() -> onLiveDoubleFirstCaptured(sessionToken, captureToken, raw));
    }

    private void onLiveDoubleFirstCaptured(int sessionToken, int captureToken, Bitmap raw) {
        if (isDestroyed() || sessionToken != liveDoubleSessionToken
                || doubleExposureState.hasPendingFirstExposure()) {
            recycleBitmap(raw);
            if (!isDestroyed()) {
                finishAbortedLiveDoubleCapture(captureToken);
            }
            return;
        }
        pendingDoubleExposure = raw;
        doubleExposureState.markFirstExposureCaptured();
        showDoubleExposureGhost(raw);
        armDoubleExposureFirePrompt();
        releaseCaptureLock(captureToken);
    }

    private void finishAbortedLiveDoubleCapture(int captureToken) {
        if (isDestroyed()) {
            return;
        }
        releaseCaptureLock(captureToken);
    }

    /**
     * LIVE exposure 2/2 worker: blend the armed first raw frame with the fresh second frame,
     * save once, and only then let the UI commit the advance and clear the pending session state.
     */
    private void processLiveDoubleSecond(ImageProxy image, Bitmap firstSnapshot, int sessionToken,
                                         boolean mirrorHorizontally, boolean intoRoll,
                                         long captureTimeMillis, ResolutionPreset capturePreset,
                                         int chamberIndex, int focalLengthMm, int captureToken) {
        Bitmap secondRaw = null;
        Bitmap processed = null;
        Bitmap nextThumbnail = null;
        try {
            try {
                secondRaw = decodeNormalizedExposure(image, mirrorHorizontally, capturePreset);
            } catch (RuntimeException error) {
                Log.e(TAG, "Unable to convert second double exposure", error);
                postCaptureError(R.string.capture_failed, captureToken);
                return;
            }
            if (sessionToken != liveDoubleSessionToken) {
                runOnUiThread(() -> finishAbortedLiveDoubleCapture(captureToken));
                return;
            }
            try {
                processed = filmProcessor.processDoubleExposure(firstSnapshot, secondRaw, false);
                if (sessionToken != liveDoubleSessionToken) {
                    runOnUiThread(() -> finishAbortedLiveDoubleCapture(captureToken));
                    return;
                }
                nextThumbnail = saveProcessedBitmap(processed, FilmStyle.HOLGA_2X,
                        intoRoll, captureTimeMillis, focalLengthMm);
            } catch (IOException error) {
                Log.e(TAG, "Unable to save double exposure", error);
                postCaptureError(R.string.save_failed, captureToken);
                return;
            } catch (RuntimeException error) {
                Log.e(TAG, "Unable to process double exposure", error);
                postCaptureError(R.string.processing_failed, captureToken);
                return;
            }
            if (intoRoll) {
                final int updatedCount = rollStore.count();
                runOnUiThread(() -> onLiveDoubleRollSaved(
                        updatedCount, chamberIndex, captureToken));
            } else {
                final Bitmap thumbnail = nextThumbnail;
                nextThumbnail = null;
                runOnUiThread(() -> onLiveDoublePhotoSaved(
                        thumbnail, chamberIndex, captureToken));
            }
        } finally {
            recycleBitmap(nextThumbnail);
            recycleBitmap(processed);
            recycleBitmap(secondRaw);
            recycleBitmap(firstSnapshot);
        }
    }

    /**
     * BLIND double-burst frame 1 worker. Keeps the normalized raw frame and hands it to the main
     * thread, which waits ~380 ms before firing the second shutter while isCapturing stays locked.
     */
    private void processBlindBurstFirst(ImageProxy image, boolean mirrorHorizontally, boolean intoRoll,
                                        long captureTimeMillis, ResolutionPreset capturePreset,
                                        int focalLengthMm, int captureToken) {
        final Bitmap firstRaw;
        try {
            firstRaw = decodeNormalizedExposure(image, mirrorHorizontally, capturePreset);
        } catch (RuntimeException error) {
            Log.e(TAG, "Unable to develop BLIND double-burst frame 1", error);
            postCaptureError(R.string.capture_failed, captureToken);
            return;
        }
        runOnUiThread(() -> armBlindSecondBurst(firstRaw, mirrorHorizontally, intoRoll,
                captureTimeMillis, capturePreset, focalLengthMm, captureToken));
    }

    private void armBlindSecondBurst(Bitmap firstRaw, boolean mirrorHorizontally, boolean intoRoll,
                                     long captureTimeMillis, ResolutionPreset capturePreset,
                                     int focalLengthMm, int captureToken) {
        if (isDestroyed() || !isCapturing) {
            recycleBitmap(firstRaw);
            if (!isDestroyed()) {
                releaseCaptureLock(captureToken);
            }
            return;
        }
        final ImageCapture capture = imageCapture;
        if (capture == null || !cameraBound) {
            recycleBitmap(firstRaw);
            finishCaptureWithError(R.string.camera_unavailable, captureToken);
            return;
        }
        burstIntermediateRaw = firstRaw;
        final Runnable secondShot = () -> {
            burstSecondShotRunnable = null;
            final Bitmap ownedFirstRaw = burstIntermediateRaw;
            burstIntermediateRaw = null;
            if (ownedFirstRaw == null) {
                return;
            }
            if (isDestroyed() || !isCapturing) {
                recycleBitmap(ownedFirstRaw);
                return;
            }
            // Second curtain: shutter sound #2 and a slightly softer flash, still locked.
            playShutterFeedback(SECOND_BURST_FLASH_ALPHA);
            try {
                capture.takePicture(ContextCompat.getMainExecutor(MainActivity.this),
                        new ImageCapture.OnImageCapturedCallback() {
                            @Override
                            public void onCaptureSuccess(@NonNull ImageProxy image) {
                                releaseCaptureLock(captureToken);
                                if (!enqueueImageProcessing(image, () -> processBlindBurstSecond(
                                        image, ownedFirstRaw, mirrorHorizontally, intoRoll,
                                        captureTimeMillis, capturePreset, focalLengthMm,
                                        captureToken))) {
                                    recycleBitmap(ownedFirstRaw);
                                    finishCaptureWithError(
                                            R.string.processing_failed, captureToken);
                                }
                            }

                            @Override
                            public void onError(@NonNull ImageCaptureException exception) {
                                recycleBitmap(ownedFirstRaw);
                                Log.e(TAG, "BLIND double-burst frame 2 failed", exception);
                                finishCaptureWithError(R.string.capture_failed, captureToken);
                            }
                        });
            } catch (RuntimeException error) {
                recycleBitmap(ownedFirstRaw);
                Log.e(TAG, "Unable to start BLIND double-burst frame 2", error);
                finishCaptureWithError(R.string.capture_failed, captureToken);
            }
        };
        burstSecondShotRunnable = secondShot;
        mainHandler.postDelayed(secondShot, BLIND_DOUBLE_BURST_DELAY_MS);
    }

    private void processBlindBurstSecond(ImageProxy image, Bitmap firstRaw,
                                         boolean mirrorHorizontally, boolean intoRoll,
                                         long captureTimeMillis, ResolutionPreset capturePreset,
                                         int focalLengthMm, int captureToken) {
        Bitmap secondRaw = null;
        Bitmap processed = null;
        Bitmap nextThumbnail = null;
        try {
            try {
                secondRaw = decodeNormalizedExposure(image, mirrorHorizontally, capturePreset);
            } catch (RuntimeException error) {
                Log.e(TAG, "Unable to convert BLIND double-burst frame 2", error);
                postCaptureError(R.string.capture_failed, captureToken);
                return;
            }
            try {
                processed = filmProcessor.processDoubleExposure(firstRaw, secondRaw, true);
                nextThumbnail = saveProcessedBitmap(processed, FilmStyle.HOLGA_2X,
                        intoRoll, captureTimeMillis, focalLengthMm);
            } catch (IOException error) {
                Log.e(TAG, "Unable to save BLIND double-burst photo", error);
                postCaptureError(R.string.save_failed, captureToken);
                return;
            } catch (RuntimeException error) {
                Log.e(TAG, "Unable to blend BLIND double-burst photo", error);
                postCaptureError(R.string.processing_failed, captureToken);
                return;
            }
            if (intoRoll) {
                final int updatedCount = rollStore.count();
                runOnUiThread(() -> onRollFrameSaved(updatedCount));
            } else {
                final Bitmap thumbnail = nextThumbnail;
                nextThumbnail = null;
                runOnUiThread(() -> onPhotoSaved(thumbnail, FilmStyle.HOLGA_2X));
            }
        } finally {
            recycleBitmap(nextThumbnail);
            recycleBitmap(processed);
            recycleBitmap(secondRaw);
            recycleBitmap(firstRaw);
        }
    }

    private Bitmap saveProcessedBitmap(Bitmap processed, FilmStyle style, boolean intoRoll,
                                       long captureTimeMillis, int focalLengthMm) throws IOException {
        if (intoRoll) {
            rollStore.saveFrame(processed, style.name(), captureTimeMillis,
                    style.getExifCameraModel(), focalLengthMm);
            return null;
        }
        MediaStoreSaver.saveTagged(getApplicationContext(), processed, style.name(),
                captureTimeMillis, style.getExifCameraModel(), focalLengthMm);
        return createThumbnail(processed);
    }

    /**
     * Runs on the processing executor. The handed-off ImageProxy is always closed immediately
     * after conversion, before CPU processing and disk I/O begin.
     */
    private void processCapturedImage(ImageProxy image, FilmStyle style, boolean mirrorHorizontally,
                                      boolean intoRoll, long captureTimeMillis,
                                      ResolutionPreset capturePreset, int focalLengthMm,
                                      int captureToken) {
        int rotationDegrees;
        Bitmap source = null;
        try {
            rotationDegrees = image.getImageInfo().getRotationDegrees();
            source = convertImageProxyToBitmap(image);
        } catch (RuntimeException error) {
            Log.e(TAG, "Unable to convert captured image", error);
            closeImageProxy(image);
            postCaptureError(R.string.capture_failed, captureToken);
            return;
        }
        closeImageProxy(image);

        Bitmap processed = null;
        Bitmap nextThumbnail = null;
        try {
            processed = filmProcessor.process(
                    source, rotationDegrees, mirrorHorizontally, style, capturePreset);
            if (intoRoll) {
                rollStore.saveFrame(processed, style.name(), captureTimeMillis,
                        style.getExifCameraModel(), focalLengthMm);
                final int updatedCount = rollStore.count();
                runOnUiThread(() -> onRollFrameSaved(updatedCount));
            } else {
                MediaStoreSaver.saveTagged(getApplicationContext(), processed, style.name(),
                        captureTimeMillis, style.getExifCameraModel(), focalLengthMm);
                nextThumbnail = createThumbnail(processed);
                final Bitmap thumbnail = nextThumbnail;
                nextThumbnail = null;
                runOnUiThread(() -> onPhotoSaved(thumbnail, style));
            }
        } catch (IOException error) {
            Log.e(TAG, "Unable to save photo", error);
            postCaptureError(R.string.save_failed, captureToken);
        } catch (RuntimeException error) {
            Log.e(TAG, "Unable to process photo", error);
            postCaptureError(R.string.processing_failed, captureToken);
        } finally {
            if (nextThumbnail != null && !nextThumbnail.isRecycled()) {
                nextThumbnail.recycle();
            }
            if (processed != null && !processed.isRecycled()) {
                processed.recycle();
            }
            if (source != null && !source.isRecycled()) {
                source.recycle();
            }
        }
    }

    private static Bitmap convertImageProxyToBitmap(ImageProxy image) {
        try {
            return image.toBitmap();
        } catch (IllegalArgumentException | UnsupportedOperationException firstError) {
            int format = image.getFormat();
            if (format == ImageFormat.JPEG || format == ImageFormat.JPEG_R) {
                ImageProxy.PlaneProxy[] planes = image.getPlanes();
                if (planes != null && planes.length > 0) {
                    ByteBuffer buffer = planes[0].getBuffer().duplicate();
                    byte[] bytes = new byte[buffer.remaining()];
                    buffer.get(bytes);
                    Bitmap decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                    if (decoded != null) {
                        return decoded;
                    }
                }
            }
            throw firstError;
        }
    }

    private static Bitmap createThumbnail(Bitmap source) {
        int width = Math.max(1, source.getWidth() / 4);
        int height = Math.max(1, source.getHeight() / 4);
        return Bitmap.createScaledBitmap(source, width, height, true);
    }

    private void applyPhotoSavedState(Bitmap newThumbnail, FilmStyle capturedStyle) {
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
        showStyleBadge(capturedStyle);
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

    private void onLiveDoublePhotoSaved(Bitmap newThumbnail, int chamberIndex, int captureToken) {
        if (isDestroyed()) {
            recycleBitmap(newThumbnail);
            return;
        }
        applyPhotoSavedState(newThumbnail, FilmStyle.HOLGA_2X);
        completeLiveDoubleExposure(chamberIndex, captureToken);
    }

    private void onLiveDoubleRollSaved(int updatedCount, int chamberIndex, int captureToken) {
        if (isDestroyed()) {
            return;
        }
        applyRollFrameSavedState(updatedCount);
        completeLiveDoubleExposure(chamberIndex, captureToken);
        if (rollCount >= RollStore.ROLL_CAPACITY) {
            developRoll(true);
        }
    }

    /**
     * Called only after the LIVE second exposure has been saved. Clears/recycles the pending raw
     * exposure and ghost, consumes the primer, advances +1 and unlocks the next shutter press.
     */
    private void completeLiveDoubleExposure(int chamberIndex, int captureToken) {
        cancelPendingDoubleExposure();
        chamberManager.setChamber(chamberIndex);
        chamberManager.markCurrentSpent();
        revolverView.markChamberSpent(chamberIndex);
        chamberManager.advance();
        revolverView.advanceOneChamber();
        releaseCaptureLock(captureToken);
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
            styleBadge.setVisibility(View.INVISIBLE);
        }
    }

    private void showStyleBadge(FilmStyle style) {
        final int token = ++badgeToken;
        if (pendingBadgeHide != null) {
            mainHandler.removeCallbacks(pendingBadgeHide);
        }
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
                            styleBadge.setVisibility(View.INVISIBLE);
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
        if (isCapturing || rollExportInProgress) {
            return;
        }
        cancelPendingDoubleExposure();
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
            // Entering blind mode must never leave a previously revealed style on screen.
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
            intent.putExtra(GalleryActivity.EXTRA_CONTACT_PROMPT, true);
            startActivity(intent);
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
        try {
            startActivity(new Intent(this, GalleryActivity.class));
        } catch (ActivityNotFoundException error) {
            Log.w(TAG, "Unable to open gallery", error);
            Toast.makeText(this, R.string.gallery_open_failed, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        captureGeneration++;
        releaseScreenFlashForBackground();
        hideEvStepper();
        if (burstSecondShotRunnable != null) {
            mainHandler.removeCallbacks(burstSecondShotRunnable);
            burstSecondShotRunnable = null;
        }
        Bitmap burstRaw = burstIntermediateRaw;
        burstIntermediateRaw = null;
        recycleBitmap(burstRaw);
        cancelPendingDoubleExposure();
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
        }
        if (styleBadge != null) {
            styleBadge.animate().cancel();
        }
        if (zoomStateLiveData != null) {
            zoomStateLiveData.removeObservers(this);
            zoomStateLiveData = null;
        }
        zoomState = null;
        activeCamera = null;
        cameraControl = null;
        zoomRequestGeneration++;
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
            previewView.setLayerType(View.LAYER_TYPE_NONE, null);
        }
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
}
