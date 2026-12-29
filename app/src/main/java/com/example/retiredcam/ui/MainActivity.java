package com.example.retiredcam.ui;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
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
import android.util.Size;
import android.view.Display;
import android.view.HapticFeedbackConstants;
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
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.core.resolutionselector.AspectRatioStrategy;
import androidx.camera.core.resolutionselector.ResolutionSelector;
import androidx.camera.core.resolutionselector.ResolutionStrategy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.retiredcam.R;
import com.example.retiredcam.audio.SoundHelper;
import com.example.retiredcam.camera.FilmProcessor;
import com.example.retiredcam.camera.MediaStoreSaver;
import com.example.retiredcam.logic.ChamberManager;
import com.example.retiredcam.logic.FilmStyle;
import com.google.common.util.concurrent.ListenableFuture;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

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
    private ImageButton shutterButton;
    private ImageView thumbnailButton;
    private TextView flashLabel;
    private TextView lensLabel;
    private RevolverCylinderView revolverView;

    private SoundHelper soundHelper;
    private FilmProcessor filmProcessor;
    private ExecutorService processingExecutor;
    private ActivityResultLauncher<String> cameraPermissionLauncher;

    private ProcessCameraProvider cameraProvider;
    private ImageCapture imageCapture;
    private boolean cameraBound;
    private boolean cameraBindingInProgress;
    private int lensFacing = CameraSelector.LENS_FACING_BACK;
    private int flashMode = FLASH_OFF;
    private boolean hasFlashUnit;
    private boolean isCapturing;
    private boolean permissionRequestedThisSession;
    private boolean permissionPanelVisible;

    private Uri lastPhotoUri;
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
        updateShutterEnabled();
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
        shutterButton = findViewById(R.id.shutterButton);
        thumbnailButton = findViewById(R.id.thumbnailButton);
        flashLabel = findViewById(R.id.flashLabel);
        lensLabel = findViewById(R.id.lensLabel);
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
        shutterButton.setOnClickListener(v -> onShutterPressed());
        thumbnailButton.setOnClickListener(v -> openLastPhoto());
        permissionAction.setOnClickListener(v -> onPermissionActionClicked());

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
        });
    }

    private boolean hasCameraPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void showPermissionPanel(boolean show) {
        permissionPanelVisible = show;
        permissionPanel.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) {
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
        cameraBound = false;
        imageCapture = null;
        hasFlashUnit = false;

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
            updateFlashUi();
            updateLensUi();
        } else {
            cameraBound = false;
            imageCapture = null;
            hasFlashUnit = false;
            updateFlashUi();
            onCameraUnavailable();
        }
        updateShutterEnabled();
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
            imageCapture = capture;
            lensFacing = facing;
            hasFlashUnit = camera.getCameraInfo().hasFlashUnit();
            capture.setFlashMode(effectiveCameraXFlashMode());
            cameraBound = true;
            return true;
        } catch (RuntimeException error) {
            Log.w(TAG, "Unable to bind camera lens " + facing, error);
            return false;
        }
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
        cameraBound = false;
        updateShutterEnabled();
        Toast.makeText(this, R.string.camera_bind_failed, Toast.LENGTH_SHORT).show();
    }

    private void toggleLens() {
        if (isCapturing || cameraBindingInProgress) {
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
        boolean canShoot = hasCameraPermission() && cameraBound && !isCapturing && !permissionPanelVisible;
        shutterButton.setEnabled(canShoot);
    }

    private void onShutterPressed() {
        if (isCapturing) {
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
        final FilmStyle capturedStyle = chamberManager.getCurrentStyle();
        final boolean mirror = lensFacing == CameraSelector.LENS_FACING_FRONT;

        isCapturing = true;
        playShutterFeedback();
        updateShutterEnabled();

        try {
            capture.takePicture(processingExecutor, new ImageCapture.OnImageCapturedCallback() {
                @Override
                public void onCaptureSuccess(@NonNull ImageProxy image) {
                    processCapturedImage(image, capturedStyle, mirror);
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
        shutterButton.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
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
    private void processCapturedImage(ImageProxy image, FilmStyle style, boolean mirrorHorizontally) {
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
            Uri savedUri = MediaStoreSaver.save(getApplicationContext(), processed);
            nextThumbnail = createThumbnail(processed);
            final Bitmap thumbnail = nextThumbnail;
            nextThumbnail = null;
            runOnUiThread(() -> onPhotoSaved(savedUri, thumbnail, style));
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

    private void onPhotoSaved(Uri savedUri, Bitmap newThumbnail, FilmStyle capturedStyle) {
        if (isDestroyed()) {
            if (newThumbnail != null && !newThumbnail.isRecycled()) {
                newThumbnail.recycle();
            }
            return;
        }
        lastPhotoUri = savedUri;
        Bitmap oldThumbnail = thumbnailBitmap;
        thumbnailBitmap = newThumbnail;
        thumbnailButton.setImageBitmap(newThumbnail);
        thumbnailButton.setContentDescription(getString(R.string.cd_gallery));
        if (oldThumbnail != null && oldThumbnail != newThumbnail && !oldThumbnail.isRecycled()) {
            oldThumbnail.recycle();
        }

        showStyleBadge(capturedStyle);

        // The revealed chamber is the one just captured; advance both logical and visual cylinders.
        chamberManager.advance();
        revolverView.advanceOneChamber();

        isCapturing = false;
        updateShutterEnabled();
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
        updateShutterEnabled();
    }

    private void requestReload() {
        if (isCapturing) {
            return;
        }
        chamberManager.shuffle(random);
        revolverView.spinReload();
        soundHelper.playReload();
    }

    private void openLastPhoto() {
        if (lastPhotoUri == null) {
            Toast.makeText(this, R.string.no_photo_yet, Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(lastPhotoUri, "image/jpeg");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException error) {
            Toast.makeText(this, R.string.no_gallery_app, Toast.LENGTH_SHORT).show();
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
