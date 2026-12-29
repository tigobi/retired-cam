package com.example.retiredcam.ui;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageFormat;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.util.Range;
import android.util.Rational;
import android.util.Size;
import android.view.Display;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.Surface;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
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
import com.example.retiredcam.logic.FilmStyle;
import com.google.common.util.concurrent.ListenableFuture;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Retired Camera activity: permissions, CameraX binding, blind capture flow and UI orchestration.
 */
public class MainActivity extends AppCompatActivity {
    private static final String TAG = "RetiredCam";
    private static final int FLASH_OFF = 0;
    private static final int FLASH_ON = 1;
    private static final int FLASH_AUTO = 2;
    private static final long BADGE_VISIBLE_MS = 1500L;
    private static final long BADGE_FADE_OUT_MS = 180L;
    private static final float[] ZOOM_RATIOS = {1.0f, 1.5f, 2.0f};
    private static final String STATE_PREFS = "retired_camera_state";
    private static final String KEY_FRAME_COUNTER = "frame_counter";
    private static final String KEY_ROLL_MODE = "roll_mode";
    private static final float HERO_VISIBLE_FRACTION = 0.66f;
    private static final float HERO_GUIDE_GAP_DP = 8f;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private final ChamberManager chamberManager = new ChamberManager();

    private View rootView;
    private PreviewView previewView;
    private View shutterFlash;
    private TextView styleBadge;
    private View permissionPanel;
    private TextView permissionAction;
    private ImageButton flashButton;
    private ImageButton lensButton;
    private ImageButton reloadButton;
    private ImageView thumbnailButton;
    private TextView flashLabel;
    private TextView lensLabel;
    private TextView hudFrameCounter;
    private TextView hudExposure;
    private TextView hudZoom;
    private TextView hudModeBadge;
    private TextView evMinusButton;
    private TextView evPlusButton;
    private TextView zoomButton;
    private TextView modeToggleButton;
    private TextView developButton;
    private TextView peekToggleButton;
    private TextView rollCounterBadge;
    private FocusReticleView focusReticleView;
    private RevolverCylinderView revolverView;

    private SharedPreferences statePrefs;
    private RollStore rollStore;
    private int frameCounter;
    private int rollCount;
    private boolean rollMode;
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
    private int flashMode = FLASH_OFF;
    private boolean hasFlashUnit;
    private boolean exposureSupported;
    private Range<Integer> exposureRange;
    private float exposureStep;
    private int exposureIndex;
    private int zoomStepIndex;
    private float currentZoomRatio = 1.0f;
    private boolean isCapturing;
    private boolean permissionRequestedThisSession;
    private boolean permissionPanelVisible;

    private Bitmap thumbnailBitmap;
    private int badgeToken;
    private Runnable pendingBadgeHide;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        bindViews();
        applySystemBarInsets();
        configureViews();
        statePrefs = getSharedPreferences(STATE_PREFS, MODE_PRIVATE);
        rollStore = new RollStore(this);
        frameCounter = statePrefs.getInt(KEY_FRAME_COUNTER, 0);
        rollMode = statePrefs.getBoolean(KEY_ROLL_MODE, false);
        rollCount = rollStore.count();
        updateFrameHud();
        updateExposureUi();
        updateZoomUi();
        updateModeUi();
        soundHelper = new SoundHelper();
        filmProcessor = new FilmProcessor(getCacheDir());
        processingExecutor = Executors.newSingleThreadExecutor();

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
        updateLensUi();
        updateShutterEnabled();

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
        if (hasCameraPermission()) {
            showPermissionPanel(false);
            if (!cameraBound && !cameraBindingInProgress) {
                startCamera();
            }
        } else if (permissionRequestedThisSession) {
            showPermissionPanel(true);
        }
        if (rollStore != null) {
            rollCount = rollStore.count();
            updateModeUi();
        }
        updateShutterEnabled();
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
        styleBadge = findViewById(R.id.styleBadge);
        permissionPanel = findViewById(R.id.permissionPanel);
        permissionAction = findViewById(R.id.permissionAction);
        flashButton = findViewById(R.id.flashButton);
        lensButton = findViewById(R.id.lensButton);
        reloadButton = findViewById(R.id.reloadButton);
        thumbnailButton = findViewById(R.id.thumbnailButton);
        flashLabel = findViewById(R.id.flashLabel);
        lensLabel = findViewById(R.id.lensLabel);
        hudFrameCounter = findViewById(R.id.hudFrameCounter);
        hudExposure = findViewById(R.id.hudExposure);
        hudZoom = findViewById(R.id.hudZoom);
        hudModeBadge = findViewById(R.id.hudModeBadge);
        evMinusButton = findViewById(R.id.evMinusButton);
        evPlusButton = findViewById(R.id.evPlusButton);
        zoomButton = findViewById(R.id.zoomButton);
        modeToggleButton = findViewById(R.id.modeToggleButton);
        developButton = findViewById(R.id.developButton);
        peekToggleButton = findViewById(R.id.peekToggleButton);
        rollCounterBadge = findViewById(R.id.rollCounterBadge);
        focusReticleView = findViewById(R.id.focusReticleView);
        revolverView = findViewById(R.id.revolverView);
    }

    private void applySystemBarInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(rootView, (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return windowInsets;
        });
    }

    private void configureViews() {
        previewView.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        previewView.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);

        flashButton.setOnClickListener(v -> cycleFlashMode());
        lensButton.setOnClickListener(v -> toggleLens());
        reloadButton.setOnClickListener(v -> requestReload());
        thumbnailButton.setOnClickListener(v -> openGallery());
        permissionAction.setOnClickListener(v -> onPermissionActionClicked());
        evMinusButton.setOnClickListener(v -> adjustExposure(-1));
        evPlusButton.setOnClickListener(v -> adjustExposure(1));
        zoomButton.setOnClickListener(v -> cycleZoom());
        focusReticleView.setOnFocusTapListener(this::handleTapToFocus);
        modeToggleButton.setOnClickListener(v -> toggleShootingMode());
        developButton.setOnClickListener(v -> developRoll(false));
        peekToggleButton.setOnClickListener(v -> {
            revolverView.togglePeekMode();
            updatePeekUi();
        });

        revolverView.setChamberStyles(chamberManager.getChambers());
        revolverView.setPeekMode(false);
        updatePeekUi();
        configureHeroCylinderLayout();

        revolverView.setOnCylinderListener(new RevolverCylinderView.OnCylinderListener() {
            @Override
            public void onTick() {
                soundHelper.playTick();
            }

            @Override
            public void onChamberSelected(int chamberIndex) {
                chamberManager.setChamber(chamberIndex);
            }

            @Override
            public void onReloadRequested() {
                requestReload();
            }

            @Override
            public void onShutterRequested() {
                onShutterPressed();
            }
        });
    }

    private void configureHeroCylinderLayout() {
        final View heroGuide = findViewById(R.id.heroGuide);
        final float gapPx = HERO_GUIDE_GAP_DP * getResources().getDisplayMetrics().density;
        revolverView.addOnLayoutChangeListener((view, left, top, right, bottom,
                                                 oldLeft, oldTop, oldRight, oldBottom) -> {
            int width = right - left;
            if (width <= 0) {
                return;
            }
            float translationY = width * (1f - HERO_VISIBLE_FRACTION);
            if (Math.abs(view.getTranslationY() - translationY) > 0.5f) {
                view.setTranslationY(translationY);
            }
            int guideEnd = Math.round(width * HERO_VISIBLE_FRACTION + gapPx);
            ConstraintLayout.LayoutParams params =
                    (ConstraintLayout.LayoutParams) heroGuide.getLayoutParams();
            if (params.guideEnd != guideEnd) {
                params.guideEnd = guideEnd;
                heroGuide.setLayoutParams(params);
            }
        });
    }

    private void updatePeekUi() {
        boolean peek = revolverView.isPeekMode();
        peekToggleButton.setText(peek ? R.string.peek_peek : R.string.peek_blind);
        peekToggleButton.setTextColor(getColor(peek ? R.color.accent : R.color.fg_muted));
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
        ResolutionSelector selector = new ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(new ResolutionStrategy(
                        new Size(640, 480),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                .build();
        int targetRotation = currentDisplayRotation();

        cameraProvider.unbindAll();
        clearCameraReferences();

        boolean bound = tryBindUseCases(lensFacing, selector, targetRotation);
        if (!bound && lensFacing == CameraSelector.LENS_FACING_FRONT) {
            Toast.makeText(this, R.string.front_camera_unavailable, Toast.LENGTH_SHORT).show();
            lensFacing = CameraSelector.LENS_FACING_BACK;
            updateLensUi();
            bound = tryBindUseCases(lensFacing, selector, targetRotation);
        }

        cameraBindingInProgress = false;
        if (bound) {
            showPermissionPanel(false);
            focusReticleView.clear();
            updateFlashUi();
            updateLensUi();
            updateExposureUi();
            updateZoomUi();
        } else {
            clearCameraReferences();
            updateFlashUi();
            updateExposureUi();
            updateZoomUi();
            onCameraUnavailable();
        }
        updateShutterEnabled();
    }

    private void clearCameraReferences() {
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
        zoomStepIndex = 0;
        currentZoomRatio = 1.0f;
    }

    private boolean tryBindUseCases(int facing, ResolutionSelector selector, int targetRotation) {
        if (cameraProvider == null) {
            return false;
        }
        Preview preview = new Preview.Builder()
                .setResolutionSelector(selector)
                .setTargetRotation(targetRotation)
                .build();
        preview.setSurfaceProvider(previewView.getSurfaceProvider());

        ImageCapture capture = new ImageCapture.Builder()
                .setResolutionSelector(selector)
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
            capture.setFlashMode(effectiveCameraXFlashMode());
            configureExposure(camera);
            observeZoom(camera);
            cameraBound = true;
            return true;
        } catch (RuntimeException error) {
            Log.w(TAG, "Unable to bind camera lens " + facing, error);
            return false;
        }
    }

    private void configureExposure(Camera camera) {
        zoomStepIndex = 0;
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

    private void observeZoom(Camera camera) {
        if (zoomStateLiveData != null) {
            zoomStateLiveData.removeObservers(this);
        }
        zoomStepIndex = 0;
        zoomStateLiveData = camera.getCameraInfo().getZoomState();
        zoomState = zoomStateLiveData.getValue();
        currentZoomRatio = zoomState == null ? 1.0f : zoomState.getZoomRatio();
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
    }

    private void cycleZoom() {
        if (cameraControl == null) {
            Toast.makeText(this, R.string.zoom_unavailable, Toast.LENGTH_SHORT).show();
            return;
        }
        ZoomState state = zoomState;
        if (state == null && zoomStateLiveData != null) {
            state = zoomStateLiveData.getValue();
        }
        if (state == null) {
            Toast.makeText(this, R.string.zoom_unavailable, Toast.LENGTH_SHORT).show();
            return;
        }
        zoomStepIndex = (zoomStepIndex + 1) % ZOOM_RATIOS.length;
        float nominal = ZOOM_RATIOS[zoomStepIndex];
        float target = Math.max(state.getMinZoomRatio(), Math.min(state.getMaxZoomRatio(), nominal));
        if (Math.abs(target - state.getZoomRatio()) < 0.001f) {
            currentZoomRatio = state.getZoomRatio();
            updateZoomUi();
            return;
        }
        try {
            cameraControl.setZoomRatio(target);
            currentZoomRatio = target;
            soundHelper.playLensWhir();
        } catch (RuntimeException error) {
            Log.w(TAG, "Unable to set zoom ratio", error);
            Toast.makeText(this, R.string.zoom_unavailable, Toast.LENGTH_SHORT).show();
        }
        updateZoomUi();
    }

    private void updateFrameHud() {
        hudFrameCounter.setText(getString(R.string.hud_frame_format, frameCounter));
    }

    private void updateExposureUi() {
        if (!exposureSupported || exposureRange == null) {
            hudExposure.setText(R.string.hud_ev_unsupported);
            evMinusButton.setEnabled(false);
            evPlusButton.setEnabled(false);
            evMinusButton.setAlpha(0.35f);
            evPlusButton.setAlpha(0.35f);
            return;
        }
        hudExposure.setText(getString(R.string.hud_ev_format, exposureIndex * exposureStep));
        boolean canDecrease = exposureIndex > exposureRange.getLower();
        boolean canIncrease = exposureIndex < exposureRange.getUpper();
        evMinusButton.setEnabled(canDecrease);
        evPlusButton.setEnabled(canIncrease);
        evMinusButton.setAlpha(canDecrease ? 1f : 0.35f);
        evPlusButton.setAlpha(canIncrease ? 1f : 0.35f);
    }

    private void updateZoomUi() {
        String zoomText = getString(R.string.hud_zoom_format, currentZoomRatio);
        hudZoom.setText(zoomText);
        zoomButton.setText(zoomText);
        boolean available = cameraControl != null;
        zoomButton.setEnabled(available);
        zoomButton.setAlpha(available ? 1f : 0.35f);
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
        updateExposureUi();
        updateZoomUi();
        updateShutterEnabled();
        Toast.makeText(this, R.string.camera_bind_failed, Toast.LENGTH_SHORT).show();
    }

    private void toggleLens() {
        if (isCapturing || cameraBindingInProgress || rollExportInProgress) {
            return;
        }
        lensFacing = lensFacing == CameraSelector.LENS_FACING_BACK
                ? CameraSelector.LENS_FACING_FRONT
                : CameraSelector.LENS_FACING_BACK;
        updateLensUi();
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
        if (!hasFlashUnit) {
            updateFlashUi();
            Toast.makeText(this, R.string.flash_unavailable, Toast.LENGTH_SHORT).show();
            return;
        }
        flashMode = (flashMode + 1) % 3;
        imageCapture.setFlashMode(effectiveCameraXFlashMode());
        updateFlashUi();
    }

    private int effectiveCameraXFlashMode() {
        if (!hasFlashUnit) {
            return ImageCapture.FLASH_MODE_OFF;
        }
        switch (flashMode) {
            case FLASH_ON:
                return ImageCapture.FLASH_MODE_ON;
            case FLASH_AUTO:
                return ImageCapture.FLASH_MODE_AUTO;
            case FLASH_OFF:
            default:
                return ImageCapture.FLASH_MODE_OFF;
        }
    }

    private void updateFlashUi() {
        int effectiveMode = hasFlashUnit ? flashMode : FLASH_OFF;
        switch (effectiveMode) {
            case FLASH_ON:
                flashButton.setImageResource(R.drawable.ic_flash_on);
                flashLabel.setText(R.string.flash_on);
                break;
            case FLASH_AUTO:
                flashButton.setImageResource(R.drawable.ic_flash_auto);
                flashLabel.setText(R.string.flash_auto);
                break;
            case FLASH_OFF:
            default:
                flashButton.setImageResource(R.drawable.ic_flash_off);
                flashLabel.setText(R.string.flash_off);
                break;
        }
        flashButton.setAlpha(hasFlashUnit ? 1f : 0.45f);
    }

    private void updateLensUi() {
        boolean front = lensFacing == CameraSelector.LENS_FACING_FRONT;
        lensLabel.setText(front ? R.string.lens_front : R.string.lens_rear);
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

        int selectedChamber = revolverView.settleNow();
        chamberManager.setChamber(selectedChamber);
        chamberManager.markCurrentSpent();
        revolverView.markChamberSpent(selectedChamber);
        final FilmStyle capturedStyle = chamberManager.getCurrentStyle();
        final boolean mirror = lensFacing == CameraSelector.LENS_FACING_FRONT;
        final boolean intoRoll = rollMode;
        final long captureTimeMillis = System.currentTimeMillis();
        if (intoRoll) {
            hideStyleBadgeImmediately();
        }

        isCapturing = true;
        playShutterFeedback();
        updateShutterEnabled();
        updateModeUi();

        try {
            capture.takePicture(processingExecutor, new ImageCapture.OnImageCapturedCallback() {
                @Override
                public void onCaptureSuccess(@NonNull ImageProxy image) {
                    processCapturedImage(image, capturedStyle, mirror, intoRoll, captureTimeMillis);
                }

                @Override
                public void onError(@NonNull ImageCaptureException exception) {
                    Log.e(TAG, "ImageCapture failed", exception);
                    postCaptureError(R.string.capture_failed);
                }
            });
        } catch (RuntimeException error) {
            Log.e(TAG, "Unable to start capture", error);
            finishCaptureWithError(R.string.capture_failed);
        }
    }

    private void playShutterFeedback() {
        soundHelper.playShutter();
        shutterFlash.animate().cancel();
        shutterFlash.setAlpha(0f);
        shutterFlash.animate()
                .alpha(0.82f)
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
     * Runs on the processing executor. ImageProxy is owned by this callback and is always closed
     * in the finally block that protects conversion.
     */
    private void processCapturedImage(ImageProxy image, FilmStyle style, boolean mirrorHorizontally,
                                      boolean intoRoll, long captureTimeMillis) {
        int rotationDegrees;
        Bitmap source = null;
        try {
            rotationDegrees = image.getImageInfo().getRotationDegrees();
            source = convertImageProxyToBitmap(image);
        } catch (RuntimeException error) {
            Log.e(TAG, "Unable to convert captured image", error);
            postCaptureError(R.string.capture_failed);
            return;
        } finally {
            try {
                image.close();
            } catch (RuntimeException error) {
                Log.w(TAG, "ImageProxy close failed", error);
            }
        }

        Bitmap processed = null;
        Bitmap nextThumbnail = null;
        try {
            processed = filmProcessor.process(source, rotationDegrees, mirrorHorizontally, style);
            if (intoRoll) {
                rollStore.saveFrame(processed, style.name(), captureTimeMillis);
                final int updatedCount = rollStore.count();
                runOnUiThread(() -> onRollFrameSaved(updatedCount));
            } else {
                MediaStoreSaver.saveTagged(
                        getApplicationContext(), processed, style.name(), captureTimeMillis);
                nextThumbnail = createThumbnail(processed);
                final Bitmap thumbnail = nextThumbnail;
                nextThumbnail = null;
                runOnUiThread(() -> onPhotoSaved(thumbnail, style));
            }
        } catch (IOException error) {
            Log.e(TAG, "Unable to save photo", error);
            postCaptureError(R.string.save_failed);
        } catch (RuntimeException error) {
            Log.e(TAG, "Unable to process photo", error);
            postCaptureError(R.string.processing_failed);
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

    private void onPhotoSaved(Bitmap newThumbnail, FilmStyle capturedStyle) {
        if (isDestroyed()) {
            if (newThumbnail != null && !newThumbnail.isRecycled()) {
                newThumbnail.recycle();
            }
            return;
        }
        Bitmap oldThumbnail = thumbnailBitmap;
        thumbnailBitmap = newThumbnail;
        updateThumbnailDisplay();
        if (oldThumbnail != null && oldThumbnail != newThumbnail && !oldThumbnail.isRecycled()) {
            oldThumbnail.recycle();
        }

        frameCounter++;
        statePrefs.edit().putInt(KEY_FRAME_COUNTER, frameCounter).apply();
        updateFrameHud();
        showStyleBadge(capturedStyle);

        // The revealed chamber is the one just captured; advance both logical and visual cylinders.
        chamberManager.advance();
        revolverView.advanceOneChamber();

        isCapturing = false;
        updateModeUi();
        updateShutterEnabled();
    }

    private void onRollFrameSaved(int updatedCount) {
        if (isDestroyed()) {
            return;
        }
        rollCount = updatedCount;
        frameCounter++;
        statePrefs.edit().putInt(KEY_FRAME_COUNTER, frameCounter).apply();
        updateFrameHud();

        // Blind mode never reveals the style badge; only the private roll counter moves.
        chamberManager.advance();
        revolverView.advanceOneChamber();

        isCapturing = false;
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
            styleBadge.setVisibility(View.INVISIBLE);
        }
    }

    private void showStyleBadge(FilmStyle style) {
        final int token = ++badgeToken;
        if (pendingBadgeHide != null) {
            mainHandler.removeCallbacks(pendingBadgeHide);
        }
        styleBadge.animate().cancel();
        styleBadge.setText(style.getDisplayLabel());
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

    private void postCaptureError(int messageRes) {
        runOnUiThread(() -> finishCaptureWithError(messageRes));
    }

    private void finishCaptureWithError(int messageRes) {
        if (isDestroyed()) {
            return;
        }
        Toast.makeText(this, messageRes, Toast.LENGTH_SHORT).show();
        isCapturing = false;
        updateModeUi();
        updateShutterEnabled();
    }

    private void requestReload() {
        if (isCapturing || rollExportInProgress) {
            return;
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
            // Entering blind mode must never leave a previously revealed style on screen.
            hideStyleBadgeImmediately();
        }
        rollCount = rollStore.count();
        updateModeUi();
        updateShutterEnabled();
    }

    private void updateModeUi() {
        String modeLabel = getString(rollMode ? R.string.hud_mode_roll : R.string.hud_mode_instant);
        modeToggleButton.setText(modeLabel);
        hudModeBadge.setText(modeLabel);

        boolean busy = isCapturing || rollExportInProgress;
        modeToggleButton.setEnabled(!busy);
        modeToggleButton.setAlpha(busy ? 0.45f : 1f);

        developButton.setVisibility(rollMode ? View.VISIBLE : View.GONE);
        boolean canDevelop = rollMode && !busy && rollCount > 0;
        developButton.setEnabled(canDevelop);
        developButton.setAlpha(canDevelop ? 1f : 0.45f);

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
