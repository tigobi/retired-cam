package com.example.retiredcam.ui;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.exifinterface.media.ExifInterface;

import com.example.retiredcam.R;
import com.example.retiredcam.camera.FilmProcessOptions;
import com.example.retiredcam.camera.FilmProcessor;
import com.example.retiredcam.camera.MediaStoreSaver;
import com.example.retiredcam.logic.CartridgeAppearance;
import com.example.retiredcam.logic.ExifDateParser;
import com.example.retiredcam.logic.FilmStyle;
import com.example.retiredcam.logic.LabAspectRatio;
import com.example.retiredcam.logic.LabState;
import com.example.retiredcam.logic.ResolutionPreset;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Photo Lab: applies the same film engine used by the camera to any device photo picked without
 * storage permissions. Preview jobs run latest-wins on a single background executor.
 */
public class LabActivity extends AppCompatActivity {
    private static final String TAG = "RetiredLab";
    private static final int PREVIEW_MAX_SIDE = 900;
    private static final LabAspectRatio[] FORMAT_ORDER = {
            LabAspectRatio.ORIGINAL,
            LabAspectRatio.RATIO_4_3,
            LabAspectRatio.RATIO_3_2,
            LabAspectRatio.RATIO_1_1
    };

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final LabState state = new LabState();
    private final List<TextView> styleButtons = new ArrayList<>();
    private final List<Bitmap> retiredSecondBitmaps = new ArrayList<>();

    private ExecutorService labExecutor;
    private ActivityResultLauncher<Intent> secondPhotoLauncher;
    private ImageView previewImage;
    private ProgressBar previewProgress;
    private TextView saveButton;
    private TextView resolutionPill;
    private TextView stampToggle;
    private TextView secondPhotoButton;
    private View contextRow;
    private final TextView[] formatButtons = new TextView[FORMAT_ORDER.length];

    private Bitmap sourcePreviewBitmap;
    private Bitmap secondPreviewBitmap;
    private Bitmap previewOutputBitmap;
    private int sourceRotation;
    private boolean sourceMirror;
    private int secondRotation;
    private boolean secondMirror;
    private long sourceTimestampMillis = System.currentTimeMillis();
    private long renderSeed;
    private Uri sourceUri;
    private boolean sourceReady;
    private boolean saving;
    private volatile boolean closed;
    private volatile int loadGeneration;
    private volatile int previewGeneration;
    private volatile int secondLoadGeneration;

    public static Intent createIntent(Context context, Uri sourceUri) {
        Intent intent = new Intent(context, LabActivity.class);
        intent.setData(sourceUri);
        intent.setClipData(ClipData.newRawUri("lab_photo", sourceUri));
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return intent;
    }

    public static Intent createPhotoPickerIntent() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*");
        }
        return new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*");
    }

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
        setContentView(R.layout.activity_lab);
        labExecutor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "RetiredCam-Lab");
            thread.setDaemon(true);
            return thread;
        });
        bindViews();
        applyInsets();
        setupStyleButtons();
        setupFormatButtons();
        bindListeners();
        registerSecondPhotoLauncher();
        updateStyleUi();
        updateFormatUi();
        updateResolutionUi();
        updateContextUi();
        updateControls();

        sourceUri = getIntent().getData();
        if (sourceUri == null) {
            Toast.makeText(this, R.string.lab_load_error, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        loadSourcePhoto(sourceUri);
    }

    private void bindViews() {
        previewImage = findViewById(R.id.labPreviewImage);
        previewProgress = findViewById(R.id.labPreviewProgress);
        saveButton = findViewById(R.id.labSaveButton);
        resolutionPill = findViewById(R.id.labResolutionPill);
        stampToggle = findViewById(R.id.labStampToggle);
        secondPhotoButton = findViewById(R.id.labSecondPhotoButton);
        contextRow = findViewById(R.id.labContextRow);
        formatButtons[0] = findViewById(R.id.labFormatOrig);
        formatButtons[1] = findViewById(R.id.labFormat43);
        formatButtons[2] = findViewById(R.id.labFormat32);
        formatButtons[3] = findViewById(R.id.labFormat11);
    }

    private void applyInsets() {
        final View root = findViewById(R.id.labRoot);
        final View deck = findViewById(R.id.labControlDeck);
        final int deckBottom = deck.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, 0);
            deck.setPadding(deck.getPaddingLeft(), deck.getPaddingTop(),
                    deck.getPaddingRight(), deckBottom + bars.bottom);
            return windowInsets;
        });
    }

    private void setupStyleButtons() {
        FilmStyle[] styles = FilmStyle.values();
        LinearLayout row1 = findViewById(R.id.labStyleRow1);
        LinearLayout row2 = findViewById(R.id.labStyleRow2);
        for (int i = 0; i < styles.length; i++) {
            final FilmStyle style = styles[i];
            TextView button = new TextView(this);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
            if (i % 3 != 0) {
                params.setMarginStart(dp(4));
            }
            button.setLayoutParams(params);
            button.setGravity(Gravity.CENTER);
            button.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            button.setIncludeFontPadding(false);
            button.setClickable(true);
            button.setFocusable(true);
            button.setText(StyleResources.label(this, style));
            button.setOnClickListener(v -> {
                if (saving) {
                    return;
                }
                state.setStyle(style);
                updateStyleUi();
                updateContextUi();
                schedulePreview();
            });
            (i < 3 ? row1 : row2).addView(button);
            styleButtons.add(button);
        }
    }

    private void setupFormatButtons() {
        for (int i = 0; i < FORMAT_ORDER.length; i++) {
            final LabAspectRatio ratio = FORMAT_ORDER[i];
            formatButtons[i].setOnClickListener(v -> {
                if (saving) {
                    return;
                }
                state.setAspectRatio(ratio);
                updateFormatUi();
                schedulePreview();
            });
        }
    }

    private void bindListeners() {
        findViewById(R.id.labBackButton).setOnClickListener(v -> finish());
        saveButton.setOnClickListener(v -> saveToGallery());
        resolutionPill.setOnClickListener(v -> {
            if (saving) {
                return;
            }
            state.cycleResolutionPreset();
            updateResolutionUi();
            schedulePreview();
        });
        stampToggle.setOnClickListener(v -> {
            if (saving) {
                return;
            }
            state.setStampEnabled(!state.isStampEnabled());
            updateContextUi();
            schedulePreview();
        });
        secondPhotoButton.setOnClickListener(v -> {
            if (saving) {
                return;
            }
            if (state.hasSecondPhotoUri()) {
                clearSecondPhoto();
            } else {
                launchSecondPhotoPicker();
            }
        });
    }

    private void registerSecondPhotoLauncher() {
        secondPhotoLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) {
                        return;
                    }
                    Uri uri = result.getData().getData();
                    if (uri != null) {
                        try {
                            getContentResolver().takePersistableUriPermission(
                                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        } catch (RuntimeException ignored) {
                            // Photo Picker grants are session-scoped; the returned grant is enough.
                        }
                        loadSecondPhoto(uri);
                    }
                });
    }

    private void updateStyleUi() {
        FilmStyle[] styles = FilmStyle.values();
        for (int i = 0; i < styleButtons.size() && i < styles.length; i++) {
            FilmStyle style = styles[i];
            TextView button = styleButtons.get(i);
            boolean active = state.getStyle() == style;
            GradientDrawable background = new GradientDrawable();
            background.setShape(GradientDrawable.RECTANGLE);
            background.setColor(active ? 0xFF1E1E22 : 0xFF141416);
            background.setCornerRadius(dp(6));
            background.setStroke(dp(active ? 1.5f : 1f),
                    active ? getColor(R.color.accent) : 0xFF2C2C32);
            button.setBackground(background);
            button.setTextColor(getColor(active ? R.color.fg : R.color.fg_muted));
            button.setText(StyleResources.label(this, style));
            GradientDrawable dot = new GradientDrawable();
            dot.setShape(GradientDrawable.OVAL);
            dot.setColor(CartridgeAppearance.liveRimColor(style));
            dot.setSize(dp(6), dp(6));
            button.setCompoundDrawablesWithIntrinsicBounds(dot, null, null, null);
            button.setCompoundDrawablePadding(dp(5));
            button.setSelected(active);
        }
    }

    private void updateFormatUi() {
        boolean russian = LocaleManager.LANG_RU.equals(LocaleManager.currentLanguage(this));
        for (int i = 0; i < FORMAT_ORDER.length; i++) {
            LabAspectRatio ratio = FORMAT_ORDER[i];
            boolean active = state.getAspectRatio() == ratio;
            formatButtons[i].setText(ratio.getLabel(russian));
            formatButtons[i].setBackgroundResource(
                    active ? R.drawable.bg_segment_active : 0);
            formatButtons[i].setTextColor(getColor(
                    active ? R.color.fg : R.color.mode_inactive));
            formatButtons[i].setSelected(active);
        }
    }

    private void updateResolutionUi() {
        resolutionPill.setText(state.getResolutionPreset().getLabel());
    }

    private void updateContextUi() {
        boolean stampStyle = state.isStampRelevant();
        boolean holga = state.isSecondPhotoRelevant();
        contextRow.setVisibility(stampStyle || holga ? View.VISIBLE : View.GONE);
        stampToggle.setVisibility(stampStyle ? View.VISIBLE : View.GONE);
        secondPhotoButton.setVisibility(holga ? View.VISIBLE : View.GONE);
        if (stampStyle) {
            stampToggle.setText(state.isStampEnabled()
                    ? R.string.lab_stamp_on : R.string.lab_stamp_off);
            stampToggle.setTextColor(getColor(state.isStampEnabled()
                    ? R.color.fg : R.color.mode_inactive));
        }
        if (holga) {
            boolean loaded = state.hasSecondPhotoUri();
            secondPhotoButton.setText(loaded
                    ? R.string.lab_second_loaded : R.string.lab_add_second);
            secondPhotoButton.setTextColor(getColor(loaded ? R.color.accent : R.color.fg));
        }
    }

    private void updateControls() {
        boolean enabled = sourceReady && !saving;
        saveButton.setEnabled(enabled);
        saveButton.setAlpha(enabled ? 1f : 0.4f);
        resolutionPill.setAlpha(saving ? 0.5f : 1f);
        stampToggle.setAlpha(saving ? 0.5f : 1f);
        secondPhotoButton.setAlpha(saving ? 0.5f : 1f);
    }

    private void loadSourcePhoto(Uri uri) {
        final int generation = ++loadGeneration;
        previewProgress.setVisibility(View.VISIBLE);
        labExecutor.execute(() -> {
            Bitmap decoded = null;
            try {
                final PhotoMeta meta = readPhotoMeta(getContentResolver(), uri);
                decoded = decodeBitmapMaxSide(getContentResolver(), uri, PREVIEW_MAX_SIDE);
                final Bitmap ready = decoded;
                decoded = null;
                mainHandler.post(() -> {
                    if (closed || isDestroyed() || generation != loadGeneration) {
                        recycle(ready);
                        return;
                    }
                    recycle(sourcePreviewBitmap);
                    sourcePreviewBitmap = ready;
                    sourceRotation = meta.rotationDegrees;
                    sourceMirror = meta.mirrorHorizontally;
                    sourceTimestampMillis = meta.timestampMillis;
                    renderSeed = seedFor(uri);
                    sourceReady = true;
                    updateControls();
                    schedulePreview();
                });
            } catch (IOException | RuntimeException error) {
                recycle(decoded);
                Log.w(TAG, "Unable to load source photo", error);
                mainHandler.post(() -> {
                    if (closed || isDestroyed() || generation != loadGeneration) {
                        return;
                    }
                    previewProgress.setVisibility(View.GONE);
                    Toast.makeText(this, R.string.lab_load_error, Toast.LENGTH_SHORT).show();
                    finish();
                });
            }
        });
    }

    private void schedulePreview() {
        if (!sourceReady || sourcePreviewBitmap == null || labExecutor == null) {
            return;
        }
        final int generation = ++previewGeneration;
        final Bitmap source = sourcePreviewBitmap;
        final int rotation = sourceRotation;
        final boolean mirror = sourceMirror;
        final FilmStyle style = state.getStyle();
        final LabAspectRatio aspect = state.getAspectRatio();
        final ResolutionPreset preset = state.getResolutionPreset();
        final boolean stampEnabled = state.isStampEnabled();
        final long stampTimestamp = sourceTimestampMillis;
        final long seed = renderSeed;
        final Bitmap second = style == FilmStyle.HOLGA_2X && state.hasSecondPhotoUri()
                ? secondPreviewBitmap : null;
        final int secondRot = secondRotation;
        final boolean secondMir = secondMirror;
        previewProgress.setVisibility(View.VISIBLE);
        labExecutor.execute(() -> {
            if (closed || generation != previewGeneration) {
                return;
            }
            Bitmap result = null;
            try {
                FilmProcessOptions options = new FilmProcessOptions(
                        style, aspect, null, preset, stampEnabled, stampTimestamp,
                        second, secondRot, secondMir);
                result = new FilmProcessor(seed).process(source, rotation, mirror, options);
                final Bitmap ready = result;
                result = null;
                mainHandler.post(() -> {
                    if (closed || isDestroyed() || generation != previewGeneration) {
                        recycle(ready);
                        return;
                    }
                    previewProgress.setVisibility(View.GONE);
                    Bitmap old = previewOutputBitmap;
                    previewOutputBitmap = ready;
                    previewImage.setImageBitmap(ready);
                    recycle(old);
                });
            } catch (RuntimeException error) {
                recycle(result);
                Log.w(TAG, "Unable to render preview", error);
                mainHandler.post(() -> {
                    if (closed || isDestroyed() || generation != previewGeneration) {
                        return;
                    }
                    previewProgress.setVisibility(View.GONE);
                    Toast.makeText(this, R.string.lab_load_error, Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private void launchSecondPhotoPicker() {
        try {
            secondPhotoLauncher.launch(createPhotoPickerIntent());
        } catch (ActivityNotFoundException error) {
            Toast.makeText(this, R.string.lab_load_error, Toast.LENGTH_SHORT).show();
        }
    }

    private void loadSecondPhoto(Uri uri) {
        final int generation = ++secondLoadGeneration;
        labExecutor.execute(() -> {
            Bitmap decoded = null;
            try {
                final PhotoMeta meta = readPhotoMeta(getContentResolver(), uri);
                decoded = decodeBitmapMaxSide(getContentResolver(), uri, PREVIEW_MAX_SIDE);
                final Bitmap ready = decoded;
                decoded = null;
                mainHandler.post(() -> {
                    if (closed || isDestroyed() || generation != secondLoadGeneration) {
                        recycle(ready);
                        return;
                    }
                    state.setSecondPhotoUri(uri.toString());
                    secondRotation = meta.rotationDegrees;
                    secondMirror = meta.mirrorHorizontally;
                    if (secondPreviewBitmap != null) {
                        retiredSecondBitmaps.add(secondPreviewBitmap);
                    }
                    secondPreviewBitmap = ready;
                    updateContextUi();
                    schedulePreview();
                });
            } catch (IOException | RuntimeException error) {
                recycle(decoded);
                Log.w(TAG, "Unable to load second photo", error);
                mainHandler.post(() -> {
                    if (closed || isDestroyed() || generation != secondLoadGeneration) {
                        return;
                    }
                    Toast.makeText(this, R.string.lab_load_error, Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private void clearSecondPhoto() {
        secondLoadGeneration++;
        state.clearSecondPhotoUri();
        if (secondPreviewBitmap != null) {
            retiredSecondBitmaps.add(secondPreviewBitmap);
            secondPreviewBitmap = null;
        }
        updateContextUi();
        schedulePreview();
    }

    private void saveToGallery() {
        if (!sourceReady || saving) {
            return;
        }
        saving = true;
        updateControls();
        final Uri source = sourceUri;
        final FilmStyle style = state.getStyle();
        final LabAspectRatio aspect = state.getAspectRatio();
        final ResolutionPreset preset = state.getResolutionPreset();
        final boolean stampEnabled = state.isStampEnabled();
        final long stampTimestamp = sourceTimestampMillis;
        final long seed = renderSeed;
        final int sourceRot = sourceRotation;
        final boolean sourceMir = sourceMirror;
        final String secondUriString = style == FilmStyle.HOLGA_2X && state.hasSecondPhotoUri()
                ? state.getSecondPhotoUri() : null;
        final int secondRot = secondRotation;
        final boolean secondMir = secondMirror;

        labExecutor.execute(() -> {
            Bitmap first = null;
            Bitmap second = null;
            Bitmap output = null;
            try {
                ContentResolver resolver = getContentResolver();
                int decodeSide = preset.getLandscapeWidth();
                first = decodeBitmapMaxSide(resolver, source, decodeSide);
                if (secondUriString != null) {
                    second = decodeBitmapMaxSide(
                            resolver, Uri.parse(secondUriString), decodeSide);
                }
                FilmProcessOptions options = new FilmProcessOptions(
                        style, aspect, null, preset, stampEnabled, stampTimestamp,
                        second, secondRot, secondMir);
                output = new FilmProcessor(seed).process(first, sourceRot, sourceMir, options);
                MediaStoreSaver.saveTagged(getApplicationContext(), output, style.name(),
                        System.currentTimeMillis(), style.getExifCameraModel(), 0);
                mainHandler.post(() -> {
                    if (closed || isDestroyed()) {
                        return;
                    }
                    saving = false;
                    Toast.makeText(this, R.string.lab_saved, Toast.LENGTH_SHORT).show();
                    setResult(Activity.RESULT_OK);
                    finish();
                });
            } catch (IOException | RuntimeException error) {
                Log.e(TAG, "Unable to save Lab photo", error);
                mainHandler.post(() -> {
                    if (closed || isDestroyed()) {
                        return;
                    }
                    saving = false;
                    updateControls();
                    Toast.makeText(this, R.string.lab_load_error, Toast.LENGTH_SHORT).show();
                });
            } finally {
                recycle(first);
                recycle(second);
                recycle(output);
            }
        });
    }

    private static PhotoMeta readPhotoMeta(ContentResolver resolver, Uri uri) {
        PhotoMeta meta = new PhotoMeta();
        meta.timestampMillis = System.currentTimeMillis();
        try (InputStream input = resolver.openInputStream(uri)) {
            if (input != null) {
                ExifInterface exif = new ExifInterface(input);
                int orientation = exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
                meta.rotationDegrees = ExifDateParser.rotationDegreesForOrientation(orientation);
                meta.mirrorHorizontally = ExifDateParser.isMirroredOrientation(orientation);
                String rawDate = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL);
                if (rawDate == null || rawDate.trim().isEmpty()) {
                    rawDate = exif.getAttribute(ExifInterface.TAG_DATETIME);
                }
                meta.timestampMillis = ExifDateParser.parseExifDate(
                        rawDate, meta.timestampMillis);
            }
        } catch (IOException | RuntimeException ignored) {
            // Keep upright orientation and current-time fallback for metadata-less images.
        }
        return meta;
    }

    private static Bitmap decodeBitmapMaxSide(ContentResolver resolver, Uri uri, int maxSide)
            throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream input = resolver.openInputStream(uri)) {
            if (input == null) {
                throw new IOException("Unable to open image stream");
            }
            BitmapFactory.decodeStream(input, null, bounds);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw new IOException("Unable to decode image bounds");
        }
        int sampleSize = 1;
        int longest = Math.max(bounds.outWidth, bounds.outHeight);
        while (longest / (sampleSize * 2) >= maxSide) {
            sampleSize *= 2;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap decoded;
        try (InputStream input = resolver.openInputStream(uri)) {
            if (input == null) {
                throw new IOException("Unable to open image stream");
            }
            decoded = BitmapFactory.decodeStream(input, null, options);
        }
        if (decoded == null) {
            throw new IOException("Unable to decode image");
        }
        int decodedLongest = Math.max(decoded.getWidth(), decoded.getHeight());
        if (decodedLongest > maxSide) {
            float scale = (float) maxSide / decodedLongest;
            int width = Math.max(1, Math.round(decoded.getWidth() * scale));
            int height = Math.max(1, Math.round(decoded.getHeight() * scale));
            Bitmap scaled = Bitmap.createScaledBitmap(decoded, width, height, true);
            if (scaled != decoded) {
                decoded.recycle();
            }
            decoded = scaled;
        }
        return decoded;
    }

    private static long seedFor(Uri uri) {
        long hash = 1469598103934665603L;
        String value = uri.toString();
        for (int i = 0; i < value.length(); i++) {
            hash ^= value.charAt(i);
            hash *= 1099511628211L;
        }
        return hash;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static void recycle(Bitmap bitmap) {
        if (bitmap != null && !bitmap.isRecycled()) {
            bitmap.recycle();
        }
    }

    @Override
    protected void onDestroy() {
        closed = true;
        loadGeneration++;
        previewGeneration++;
        secondLoadGeneration++;
        mainHandler.removeCallbacksAndMessages(null);
        if (previewImage != null) {
            previewImage.setImageDrawable(null);
        }
        recycle(sourcePreviewBitmap);
        recycle(secondPreviewBitmap);
        recycle(previewOutputBitmap);
        for (Bitmap retired : retiredSecondBitmaps) {
            recycle(retired);
        }
        retiredSecondBitmaps.clear();
        sourcePreviewBitmap = null;
        secondPreviewBitmap = null;
        previewOutputBitmap = null;
        if (labExecutor != null) {
            labExecutor.shutdownNow();
        }
        super.onDestroy();
    }

    private static final class PhotoMeta {
        int rotationDegrees;
        boolean mirrorHorizontally;
        long timestampMillis;
    }
}
