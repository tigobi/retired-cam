package com.example.retiredcam.ui;

import android.app.Dialog;
import android.app.RecoverableSecurityException;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentSender;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Log;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.IntentSenderRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.example.retiredcam.R;
import com.example.retiredcam.camera.CollageGenerator;
import com.example.retiredcam.camera.GalleryPhoto;
import com.example.retiredcam.camera.PhotoExif;
import com.example.retiredcam.camera.PhotoRepository;
import com.example.retiredcam.logic.CollageTheme;
import com.example.retiredcam.logic.GallerySelectionState;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Matte-dark in-app roll: newest-first three-column MediaStore grid, fullscreen ViewPager2 detail
 * viewer, and one unified multi-select workflow for batch share, editorial collage and confirmed
 * single/batch deletion.
 */
public class GalleryActivity extends AppCompatActivity {
    private static final String TAG = "RetiredGallery";
    private static final int GRID_COLUMNS = 3;
    public static final String EXTRA_DEVELOPED_COUNT = "extra_developed_count";
    public static final String EXTRA_COLLAGE_PROMPT = "extra_collage_prompt";
    public static final String EXTRA_LATEST_PHOTO_DELETED = "extra_latest_photo_deleted";

    private static final int PENDING_CONSENT_NONE = 0;
    private static final int PENDING_CONSENT_SYSTEM_BATCH = 1;
    private static final int PENDING_CONSENT_RECOVERABLE = 2;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final List<GalleryPhoto> photos = new ArrayList<>();
    private final GallerySelectionState selectionState = new GallerySelectionState();
    private final List<GalleryPhoto> pendingConsentPhotos = new ArrayList<>();
    private final List<IntentSender> pendingRecoverableSenders = new ArrayList<>();
    private ExecutorService ioExecutor;

    private RecyclerView galleryGrid;
    private TextView galleryTitle;
    private TextView galleryCount;
    private TextView gallerySelectButton;
    private TextView galleryLabButton;
    private View gallerySelectionBar;
    private View collageInlineBar;
    private TextView collageThemeDark;
    private TextView collageThemePaper;
    private TextView galleryCreateCollageButton;
    private TextView gallerySelectionShare;
    private TextView gallerySelectionCollage;
    private TextView gallerySelectionDelete;
    private View galleryEmpty;
    private View developedPromptBar;
    private TextView developedPromptText;
    private TextView developedPromptButton;
    private View detailContainer;
    private ViewPager2 detailPager;
    private ProgressBar detailProgress;
    private TextView detailCounter;
    private TextView detailStyle;
    private TextView detailDate;

    private GalleryGridAdapter gridAdapter;
    private GalleryPagerAdapter pagerAdapter;
    private DragSelectTouchListener dragSelectTouchListener;
    private ActivityResultLauncher<IntentSenderRequest> deleteLauncher;
    private ActivityResultLauncher<Intent> labPickerLauncher;
    private ActivityResultLauncher<Intent> labActivityLauncher;
    private Dialog deleteDialog;
    private Uri pendingOpenDetailUri;
    private boolean detailVisible;
    private boolean generatingCollage;
    private CollageTheme collageTheme = CollageTheme.DARK;
    private int pendingDevelopedPromptCount;
    private int developedRollFrameCount;
    private int loadGeneration;
    private int infoGeneration;
    private int pendingConsentMode = PENDING_CONSENT_NONE;
    private int systemBarBottomInsetPx;
    private int gridBasePaddingBottomPx;
    private int selectionBarBasePaddingBottomPx;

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
        setContentView(R.layout.activity_gallery);

        ioExecutor = Executors.newFixedThreadPool(3);
        bindViews();
        applyInsets();
        registerDeleteLauncher();
        registerLabLaunchers();

        collageTheme = CollageTheme.fromStoredName(getSharedPreferences(
                CollageTheme.PREFS_NAME, MODE_PRIVATE).getString(CollageTheme.PREF_KEY, null));
        updateCollageThemeUi();

        int developedCount = getIntent().getIntExtra(EXTRA_DEVELOPED_COUNT, 0);
        boolean promptRequested = getIntent().getBooleanExtra(EXTRA_COLLAGE_PROMPT, false);
        if (promptRequested && developedCount > 0) {
            pendingDevelopedPromptCount = developedCount;
            developedRollFrameCount = developedCount;
        }

        galleryGrid.setLayoutManager(new GridLayoutManager(this, GRID_COLUMNS));
        galleryGrid.setHasFixedSize(true);
        gridAdapter = new GalleryGridAdapter(
                getContentResolver(), ioExecutor, mainHandler, this::onGridPhotoClicked);
        galleryGrid.setAdapter(gridAdapter);
        dragSelectTouchListener = new DragSelectTouchListener(
                this, galleryGrid, new DragSelectTouchListener.OnDragSelectListener() {
                    @Override
                    public void onDragSelectionStarted(int anchorPosition) {
                        onGridPhotoLongPressed(anchorPosition);
                    }

                    @Override
                    public void onDragSelectionMoved(int currentPosition) {
                        if (!selectionState.isRangeDragging()) {
                            return;
                        }
                        selectionState.updateRangeSelection(currentPosition);
                        syncGridSelection();
                        updateSelectionUi();
                    }

                    @Override
                    public void onDragSelectionFinished() {
                        selectionState.endRangeSelection();
                    }
                });
        galleryGrid.addOnItemTouchListener(dragSelectTouchListener);

        pagerAdapter = new GalleryPagerAdapter(
                getContentResolver(), ioExecutor, mainHandler,
                new GalleryPagerAdapter.OnPageLoadListener() {
                    @Override
                    public void onPageLoadStarted(Uri uri) {
                        if (detailVisible && isCurrentDetailUri(uri)) {
                            detailProgress.setVisibility(View.VISIBLE);
                        }
                    }

                    @Override
                    public void onPageLoadFinished(Uri uri) {
                        if (detailVisible && isCurrentDetailUri(uri)) {
                            detailProgress.setVisibility(View.GONE);
                        }
                    }
                });
        detailPager.setAdapter(pagerAdapter);
        detailPager.setOffscreenPageLimit(1);
        detailPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                if (detailVisible) {
                    updateDetailForPosition(position);
                }
            }
        });

        findViewById(R.id.galleryBackButton).setOnClickListener(v -> handleBack());
        ((ImageButton) findViewById(R.id.detailCloseButton)).setOnClickListener(v -> closeDetail());
        findViewById(R.id.detailShareButton).setOnClickListener(v -> shareCurrentPhoto());
        findViewById(R.id.detailOpenButton).setOnClickListener(v -> openCurrentPhotoExternally());
        findViewById(R.id.detailDeleteButton).setOnClickListener(v -> requestDeleteCurrentPhoto());
        gallerySelectButton.setOnClickListener(v -> onSelectButtonClicked());
        galleryLabButton.setOnClickListener(v -> openLabPicker());
        gallerySelectionShare.setOnClickListener(v -> shareSelectedPhotos());
        gallerySelectionCollage.setOnClickListener(v -> onCollageActionClicked());
        gallerySelectionDelete.setOnClickListener(v -> requestDeleteSelectedPhotos());
        galleryCreateCollageButton.setOnClickListener(v -> generateFromSelection());
        collageThemeDark.setOnClickListener(v -> setCollageTheme(CollageTheme.DARK));
        collageThemePaper.setOnClickListener(v -> setCollageTheme(CollageTheme.PAPER));
        developedPromptButton.setOnClickListener(v -> generateFromDevelopedRoll());
        updateSelectionUi();

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handleBack();
            }
        });
    }

    private void bindViews() {
        galleryGrid = findViewById(R.id.galleryGrid);
        galleryTitle = findViewById(R.id.galleryTitle);
        galleryCount = findViewById(R.id.galleryCount);
        gallerySelectButton = findViewById(R.id.gallerySelectButton);
        galleryLabButton = findViewById(R.id.galleryLabButton);
        gallerySelectionBar = findViewById(R.id.gallerySelectionBar);
        collageInlineBar = findViewById(R.id.collageInlineBar);
        collageThemeDark = findViewById(R.id.collageThemeDark);
        collageThemePaper = findViewById(R.id.collageThemePaper);
        galleryCreateCollageButton = findViewById(R.id.galleryCreateCollageButton);
        gallerySelectionShare = findViewById(R.id.gallerySelectionShare);
        gallerySelectionCollage = findViewById(R.id.gallerySelectionCollage);
        gallerySelectionDelete = findViewById(R.id.gallerySelectionDelete);
        galleryEmpty = findViewById(R.id.galleryEmpty);
        developedPromptBar = findViewById(R.id.developedPromptBar);
        developedPromptText = findViewById(R.id.developedPromptText);
        developedPromptButton = findViewById(R.id.developedPromptButton);
        detailContainer = findViewById(R.id.detailContainer);
        detailPager = findViewById(R.id.detailPager);
        detailProgress = findViewById(R.id.detailProgress);
        detailCounter = findViewById(R.id.detailCounter);
        detailStyle = findViewById(R.id.detailStyle);
        detailDate = findViewById(R.id.detailDate);
        gridBasePaddingBottomPx = galleryGrid.getPaddingBottom();
        selectionBarBasePaddingBottomPx = gallerySelectionBar.getPaddingBottom();
    }

    private void applyInsets() {
        View root = findViewById(R.id.galleryRoot);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            // Leave the bottom edge to the selection bar/grid so its flat panel extends behind
            // the system navigation inset while its content is padded safely above it.
            view.setPadding(bars.left, bars.top, bars.right, 0);
            systemBarBottomInsetPx = bars.bottom;
            detailContainer.setPadding(0, 0, 0, bars.bottom);
            updateBottomInsetPaddings();
            return windowInsets;
        });
    }

    private void updateBottomInsetPaddings() {
        int gridExtra = selectionState.isActive() ? 0 : systemBarBottomInsetPx;
        galleryGrid.setPadding(
                galleryGrid.getPaddingLeft(),
                galleryGrid.getPaddingTop(),
                galleryGrid.getPaddingRight(),
                gridBasePaddingBottomPx + gridExtra);
        gallerySelectionBar.setPadding(
                gallerySelectionBar.getPaddingLeft(),
                gallerySelectionBar.getPaddingTop(),
                gallerySelectionBar.getPaddingRight(),
                selectionBarBasePaddingBottomPx + systemBarBottomInsetPx);
    }

    private void registerDeleteLauncher() {
        deleteLauncher = registerForActivityResult(
                new ActivityResultContracts.StartIntentSenderForResult(),
                result -> onDeleteConsentResult(result.getResultCode()));
    }

    private void registerLabLaunchers() {
        labActivityLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK) {
                        loadPhotos();
                    }
                });
        labPickerLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() != RESULT_OK || result.getData() == null) {
                        return;
                    }
                    Uri uri = result.getData().getData();
                    if (uri == null) {
                        return;
                    }
                    try {
                        getContentResolver().takePersistableUriPermission(
                                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    } catch (RuntimeException ignored) {
                        // Photo Picker grants are session-scoped; the returned grant is enough.
                    }
                    launchLab(uri);
                });
    }

    private void openLabPicker() {
        if (generatingCollage) {
            return;
        }
        hideDevelopedPrompt();
        try {
            labPickerLauncher.launch(LabActivity.createPhotoPickerIntent());
        } catch (ActivityNotFoundException | SecurityException error) {
            Toast.makeText(this, R.string.lab_load_error, Toast.LENGTH_SHORT).show();
        }
    }

    private void launchLab(Uri uri) {
        try {
            labActivityLauncher.launch(LabActivity.createIntent(this, uri));
        } catch (ActivityNotFoundException | SecurityException error) {
            Toast.makeText(this, R.string.lab_load_error, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // While a system delete-consent dialog is pending, keep the current list/selection state
        // until its result callback applies the approved deletions.
        if (pendingConsentMode == PENDING_CONSENT_NONE) {
            loadPhotos();
        }
    }

    private void loadPhotos() {
        final int generation = ++loadGeneration;
        final ContentResolver resolver = getContentResolver();
        ioExecutor.execute(() -> {
            List<GalleryPhoto> loaded;
            try {
                loaded = PhotoRepository.queryAlbum(resolver);
            } catch (RuntimeException error) {
                Log.w(TAG, "Unable to query album", error);
                loaded = Collections.emptyList();
            }
            final List<GalleryPhoto> result = loaded;
            mainHandler.post(() -> {
                if (isDestroyed() || generation != loadGeneration) {
                    return;
                }
                applyPhotos(result);
            });
        });
    }

    private void applyPhotos(List<GalleryPhoto> loaded) {
        int previousDetailIndex = detailPager.getCurrentItem();
        if (selectionState.isActive()) {
            exitSelectionMode();
        }
        photos.clear();
        photos.addAll(loaded);
        gridAdapter.submitPhotos(photos);
        pagerAdapter.submitPhotos(photos);

        boolean empty = photos.isEmpty();
        galleryEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        galleryGrid.setVisibility(empty ? View.GONE : View.VISIBLE);
        updateSelectionUi();

        if (pendingDevelopedPromptCount > 0 && !empty && !detailVisible) {
            int developedCount = pendingDevelopedPromptCount;
            pendingDevelopedPromptCount = 0;
            showDevelopedPrompt(developedCount);
        }

        if (pendingOpenDetailUri != null) {
            Uri target = pendingOpenDetailUri;
            pendingOpenDetailUri = null;
            for (int i = 0; i < photos.size(); i++) {
                if (photos.get(i).getUri().equals(target)) {
                    openDetail(i);
                    return;
                }
            }
        }

        if (detailVisible) {
            if (empty) {
                closeDetail();
            } else {
                int next = Math.max(0, Math.min(previousDetailIndex, photos.size() - 1));
                detailPager.setCurrentItem(next, false);
                updateDetailForPosition(next);
            }
        }
    }

    private void handleBack() {
        if (detailVisible) {
            closeDetail();
        } else if (selectionState.isActive()) {
            exitSelectionMode();
        } else {
            finish();
        }
    }

    private void onGridPhotoClicked(int position) {
        if (selectionState.isActive()) {
            toggleSelection(position);
        } else {
            openDetail(position);
        }
    }

    private void onGridPhotoLongPressed(int position) {
        if (position < 0 || position >= photos.size()) {
            return;
        }
        if (!selectionState.isActive()) {
            hideDevelopedPrompt();
        }
        selectionState.beginRangeSelection(position);
        syncGridSelection();
        updateSelectionUi();
    }

    private void onSelectButtonClicked() {
        if (selectionState.isActive()) {
            exitSelectionMode();
            return;
        }
        if (generatingCollage) {
            return;
        }
        hideDevelopedPrompt();
        selectionState.enterEmpty();
        syncGridSelection();
        updateSelectionUi();
    }

    private void exitSelectionMode() {
        selectionState.exit();
        if (gridAdapter != null) {
            gridAdapter.setSelection(Collections.emptySet(), false);
        }
        updateSelectionUi();
    }

    private void toggleSelection(int position) {
        if (position < 0 || position >= photos.size() || !selectionState.isActive()) {
            return;
        }
        selectionState.toggle(position);
        syncGridSelection();
        updateSelectionUi();
    }

    private void syncGridSelection() {
        if (gridAdapter != null) {
            gridAdapter.setSelection(
                    new LinkedHashSet<>(selectionState.getSelectedPositions()),
                    selectionState.isActive());
        }
    }

    private void showDevelopedPrompt(int developedCount) {
        developedPromptBar.setVisibility(View.VISIBLE);
        developedPromptText.setText(getString(R.string.developed_prompt_format, developedCount));
        developedPromptButton.setVisibility(developedCount >= 4 ? View.VISIBLE : View.GONE);
    }

    private void hideDevelopedPrompt() {
        developedPromptBar.setVisibility(View.GONE);
    }

    private void generateFromDevelopedRoll() {
        int available = Math.min(developedRollFrameCount, photos.size());
        int count = Math.min(6, available);
        if (count < 4) {
            Toast.makeText(this, R.string.collage_need_four, Toast.LENGTH_SHORT).show();
            return;
        }
        List<GalleryPhoto> chosen = new ArrayList<>(photos.subList(0, count));
        hideDevelopedPrompt();
        generateCollage(chosen);
    }

    private void updateCollageThemeUi() {
        int activeColor = getColor(R.color.fg);
        int inactiveColor = getColor(R.color.mode_inactive);
        boolean paper = collageTheme == CollageTheme.PAPER;
        collageThemeDark.setTextColor(paper ? inactiveColor : activeColor);
        collageThemePaper.setTextColor(paper ? activeColor : inactiveColor);
        collageThemeDark.setBackgroundResource(paper ? 0 : R.drawable.bg_segment_active);
        collageThemePaper.setBackgroundResource(paper ? R.drawable.bg_segment_active : 0);
        collageThemeDark.setSelected(!paper);
        collageThemePaper.setSelected(paper);
    }

    private void setCollageTheme(CollageTheme theme) {
        if (theme == null || theme == collageTheme) {
            return;
        }
        collageTheme = theme;
        getSharedPreferences(CollageTheme.PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putString(CollageTheme.PREF_KEY, theme.name())
                .apply();
        updateCollageThemeUi();
    }

    private void updateSelectionUi() {
        boolean active = selectionState.isActive();
        int count = selectionState.getCount();
        if (active) {
            galleryCount.setText(getString(R.string.gallery_selected_count_format, count));
            gallerySelectButton.setText(R.string.gallery_cancel);
        } else {
            galleryCount.setText(getString(R.string.gallery_count_format, photos.size()));
            gallerySelectButton.setText(R.string.gallery_select);
        }
        gallerySelectionBar.setVisibility(active ? View.VISIBLE : View.GONE);
        galleryLabButton.setVisibility(active ? View.GONE : View.VISIBLE);
        galleryLabButton.setAlpha(generatingCollage ? 0.5f : 1f);

        boolean canShareOrDelete = count >= 1;
        gallerySelectionShare.setEnabled(canShareOrDelete);
        gallerySelectionShare.setAlpha(canShareOrDelete ? 1f : 0.4f);
        gallerySelectionDelete.setEnabled(canShareOrDelete);
        gallerySelectionDelete.setAlpha(canShareOrDelete ? 1f : 0.4f);

        boolean collageEligible = active && selectionState.isCollageEligible();
        collageInlineBar.setVisibility(collageEligible ? View.VISIBLE : View.GONE);
        gallerySelectionCollage.setEnabled(true);
        gallerySelectionCollage.setAlpha(
                collageEligible ? (generatingCollage ? 0.35f : 1f) : 0.4f);
        galleryCreateCollageButton.setEnabled(!generatingCollage);
        galleryCreateCollageButton.setAlpha(generatingCollage ? 0.35f : 1f);
        gallerySelectButton.setAlpha(generatingCollage && active ? 0.6f : 1f);
        updateBottomInsetPaddings();
    }

    private void onCollageActionClicked() {
        if (generatingCollage || !selectionState.isActive()) {
            return;
        }
        if (!selectionState.isCollageEligible()) {
            Toast.makeText(this, R.string.collage_need_four, Toast.LENGTH_SHORT).show();
            return;
        }
        generateFromSelection();
    }

    private List<GalleryPhoto> gatherSelectedPhotos() {
        List<GalleryPhoto> chosen = new ArrayList<>();
        for (Integer position : selectionState.getSelectedPositions()) {
            if (position != null && position >= 0 && position < photos.size()) {
                chosen.add(photos.get(position));
            }
        }
        return chosen;
    }

    private void generateFromSelection() {
        if (generatingCollage) {
            return;
        }
        if (!selectionState.isCollageEligible()) {
            Toast.makeText(this, R.string.collage_need_four, Toast.LENGTH_SHORT).show();
            return;
        }
        List<GalleryPhoto> chosen = gatherSelectedPhotos();
        if (chosen.size() < GallerySelectionState.COLLAGE_MIN_PHOTOS
                || chosen.size() > GallerySelectionState.COLLAGE_MAX_PHOTOS) {
            Toast.makeText(this, R.string.collage_need_four, Toast.LENGTH_SHORT).show();
            return;
        }
        generateCollage(chosen);
    }

    private void generateCollage(List<GalleryPhoto> chosen) {
        if (generatingCollage) {
            return;
        }
        generatingCollage = true;
        updateSelectionUi();
        Toast.makeText(this, R.string.collage_generating, Toast.LENGTH_SHORT).show();
        final List<GalleryPhoto> snapshot = new ArrayList<>(chosen);
        final CollageTheme themeSnapshot = collageTheme;
        ioExecutor.execute(() -> {
            try {
                Uri saved = CollageGenerator.generate(
                        GalleryActivity.this, snapshot, themeSnapshot);
                mainHandler.post(() -> onCollageGenerated(saved));
            } catch (IOException | RuntimeException error) {
                Log.e(TAG, "Collage generation failed", error);
                mainHandler.post(this::onCollageFailed);
            }
        });
    }

    private void onCollageGenerated(Uri uri) {
        if (isDestroyed()) {
            return;
        }
        generatingCollage = false;
        Toast.makeText(this, R.string.collage_saved, Toast.LENGTH_SHORT).show();
        if (selectionState.isActive()) {
            exitSelectionMode();
        } else {
            updateSelectionUi();
        }
        pendingOpenDetailUri = uri;
        loadPhotos();
    }

    private void onCollageFailed() {
        if (isDestroyed()) {
            return;
        }
        generatingCollage = false;
        updateSelectionUi();
        Toast.makeText(this, R.string.collage_failed, Toast.LENGTH_SHORT).show();
    }

    private void openDetail(int position) {
        if (position < 0 || position >= photos.size()) {
            return;
        }
        detailVisible = true;
        detailContainer.setVisibility(View.VISIBLE);
        detailPager.setCurrentItem(position, false);
        updateDetailForPosition(position);
    }

    private void closeDetail() {
        detailVisible = false;
        infoGeneration++;
        detailProgress.setVisibility(View.GONE);
        detailContainer.setVisibility(View.GONE);
    }

    private void updateDetailForPosition(int position) {
        if (position < 0 || position >= photos.size()) {
            return;
        }
        GalleryPhoto photo = photos.get(position);
        detailCounter.setText(getString(R.string.gallery_counter_format, position + 1, photos.size()));
        detailStyle.setText(R.string.gallery_style_placeholder);
        detailDate.setText(R.string.gallery_date_placeholder);
        detailProgress.setVisibility(pagerAdapter.isLoaded(photo.getUri()) ? View.GONE : View.VISIBLE);

        final int token = ++infoGeneration;
        final Uri uri = photo.getUri();
        final long fallbackDate = photo.getDateMillis();
        final ContentResolver resolver = getContentResolver();
        ioExecutor.execute(() -> {
            PhotoExif.Metadata metadata = PhotoExif.read(resolver, uri, fallbackDate);
            mainHandler.post(() -> {
                if (isDestroyed() || token != infoGeneration || !detailVisible) {
                    return;
                }
                detailStyle.setText(getString(R.string.gallery_style_format,
                        StyleResources.labelForTag(this, metadata.getStyleTag())));
                detailDate.setText(formatDate(metadata.getDateMillis()));
            });
        });
    }

    private static String formatDate(long millis) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(millis));
    }

    private GalleryPhoto getCurrentDetailPhoto() {
        if (photos.isEmpty()) {
            return null;
        }
        int index = detailPager.getCurrentItem();
        if (index < 0 || index >= photos.size()) {
            return null;
        }
        return photos.get(index);
    }

    private boolean isCurrentDetailUri(Uri uri) {
        GalleryPhoto current = getCurrentDetailPhoto();
        return current != null && current.getUri().equals(uri);
    }

    private void shareCurrentPhoto() {
        GalleryPhoto photo = getCurrentDetailPhoto();
        if (photo == null) {
            return;
        }
        sharePhotos(Collections.singletonList(photo));
    }

    private void shareSelectedPhotos() {
        if (!selectionState.isShareEnabled()) {
            return;
        }
        List<GalleryPhoto> chosen = gatherSelectedPhotos();
        if (chosen.isEmpty()) {
            return;
        }
        sharePhotos(chosen);
    }

    private void sharePhotos(List<GalleryPhoto> targets) {
        if (targets == null || targets.isEmpty()) {
            return;
        }
        ArrayList<Uri> uris = new ArrayList<>(targets.size());
        for (GalleryPhoto photo : targets) {
            uris.add(photo.getUri());
        }
        Intent send = new Intent(targets.size() == 1
                ? Intent.ACTION_SEND : Intent.ACTION_SEND_MULTIPLE);
        // Include every selected URI in ClipData so Android 10-15 grants read access to all
        // attachments through the chooser (including the single-photo ACTION_SEND path).
        ClipData clip = ClipData.newRawUri("photos", uris.get(0));
        for (int i = 1; i < uris.size(); i++) {
            clip.addItem(new ClipData.Item(uris.get(i)));
        }
        send.setClipData(clip);
        if (uris.size() == 1) {
            send.putExtra(Intent.EXTRA_STREAM, uris.get(0));
        } else {
            send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        }
        send.setType("image/jpeg");
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            Intent chooser = Intent.createChooser(
                    send, getString(R.string.gallery_share_chooser));
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(chooser);
        } catch (ActivityNotFoundException error) {
            Toast.makeText(this, R.string.gallery_share_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void openCurrentPhotoExternally() {
        GalleryPhoto photo = getCurrentDetailPhoto();
        if (photo == null) {
            return;
        }
        Uri uri = photo.getUri();
        Intent view = new Intent(Intent.ACTION_VIEW);
        view.setDataAndType(uri, "image/jpeg");
        view.setClipData(ClipData.newRawUri("photo", uri));
        view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(view);
        } catch (ActivityNotFoundException | SecurityException error) {
            Toast.makeText(this, R.string.gallery_open_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void requestDeleteCurrentPhoto() {
        GalleryPhoto photo = getCurrentDetailPhoto();
        if (photo == null) {
            return;
        }
        showDeleteConfirmationDialog(Collections.singletonList(photo));
    }

    private void requestDeleteSelectedPhotos() {
        if (!selectionState.isDeleteEnabled()) {
            return;
        }
        List<GalleryPhoto> chosen = gatherSelectedPhotos();
        if (chosen.isEmpty()) {
            return;
        }
        showDeleteConfirmationDialog(chosen);
    }

    private void showDeleteConfirmationDialog(final List<GalleryPhoto> targets) {
        if (targets == null || targets.isEmpty()) {
            return;
        }
        if (deleteDialog != null && deleteDialog.isShowing()) {
            return;
        }
        final List<GalleryPhoto> snapshot = new ArrayList<>(targets);
        final int count = snapshot.size();
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        View content = getLayoutInflater().inflate(
                R.layout.dialog_confirm_delete, new FrameLayout(this), false);
        dialog.setContentView(content);
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);

        TextView title = content.findViewById(R.id.deleteDialogTitle);
        TextView message = content.findViewById(R.id.deleteDialogMessage);
        TextView cancel = content.findViewById(R.id.deleteDialogCancel);
        TextView confirm = content.findViewById(R.id.deleteDialogConfirm);
        boolean multiple = count > 1;
        title.setText(multiple ? R.string.delete_dialog_title_multiple
                : R.string.delete_dialog_title_single);
        message.setText(multiple ? getString(R.string.delete_dialog_body_multiple, count)
                : getString(R.string.delete_dialog_body_single));

        cancel.setOnClickListener(v -> dialog.dismiss());
        confirm.setOnClickListener(v -> {
            dialog.dismiss();
            performDeletePhotos(snapshot);
        });
        dialog.setOnDismissListener(d -> {
            if (deleteDialog == dialog) {
                deleteDialog = null;
            }
        });
        deleteDialog = dialog;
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

    private void performDeletePhotos(final List<GalleryPhoto> targets) {
        if (targets == null || targets.isEmpty() || ioExecutor == null) {
            return;
        }
        final List<GalleryPhoto> snapshot = new ArrayList<>(targets);
        final ContentResolver resolver = getContentResolver();
        ioExecutor.execute(() -> {
            final List<GalleryPhoto> deleted = new ArrayList<>();
            final List<GalleryPhoto> consentNeeded = new ArrayList<>();
            final List<IntentSender> recoverableSenders = new ArrayList<>();
            for (GalleryPhoto photo : snapshot) {
                try {
                    int rows = resolver.delete(photo.getUri(), null, null);
                    if (rows > 0) {
                        deleted.add(photo);
                    }
                } catch (RecoverableSecurityException recoverable) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        consentNeeded.add(photo);
                    } else {
                        try {
                            IntentSender sender = recoverable.getUserAction()
                                    .getActionIntent().getIntentSender();
                            consentNeeded.add(photo);
                            recoverableSenders.add(sender);
                        } catch (RuntimeException error) {
                            Log.w(TAG, "Unable to read recoverable delete consent", error);
                        }
                    }
                } catch (SecurityException security) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        consentNeeded.add(photo);
                    } else {
                        Log.w(TAG, "Delete denied without recoverable consent", security);
                    }
                } catch (RuntimeException error) {
                    Log.w(TAG, "Delete failed", error);
                }
            }
            mainHandler.post(() -> {
                if (isDestroyed()) {
                    return;
                }
                onDeleteWorkerFinished(deleted, consentNeeded, recoverableSenders);
            });
        });
    }

    private void onDeleteWorkerFinished(List<GalleryPhoto> deleted,
                                        List<GalleryPhoto> consentNeeded,
                                        List<IntentSender> recoverableSenders) {
        if (!deleted.isEmpty()) {
            applyDeletedPhotos(deleted);
        }
        if (consentNeeded.isEmpty()) {
            if (deleted.isEmpty()) {
                Toast.makeText(this, R.string.gallery_delete_failed, Toast.LENGTH_SHORT).show();
            }
            return;
        }
        if (selectionState.isActive()) {
            exitSelectionMode();
        }
        clearPendingConsent();
        pendingConsentPhotos.addAll(consentNeeded);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            pendingConsentMode = PENDING_CONSENT_SYSTEM_BATCH;
            List<Uri> uris = new ArrayList<>(consentNeeded.size());
            for (GalleryPhoto photo : consentNeeded) {
                uris.add(photo.getUri());
            }
            try {
                IntentSender sender = MediaStore.createDeleteRequest(
                        getContentResolver(), uris).getIntentSender();
                launchDeleteIntent(sender);
            } catch (RuntimeException error) {
                Log.w(TAG, "Unable to create system delete request", error);
                clearPendingConsent();
                Toast.makeText(this, R.string.gallery_delete_failed, Toast.LENGTH_SHORT).show();
            }
        } else {
            pendingConsentMode = PENDING_CONSENT_RECOVERABLE;
            pendingRecoverableSenders.addAll(recoverableSenders);
            if (pendingRecoverableSenders.isEmpty()) {
                clearPendingConsent();
                Toast.makeText(this, R.string.gallery_delete_failed, Toast.LENGTH_SHORT).show();
            } else {
                launchNextRecoverableDelete();
            }
        }
    }

    private void onDeleteConsentResult(int resultCode) {
        if (pendingConsentMode == PENDING_CONSENT_SYSTEM_BATCH) {
            List<GalleryPhoto> approved = new ArrayList<>(pendingConsentPhotos);
            clearPendingConsent();
            if (resultCode == RESULT_OK && !approved.isEmpty() && !isDestroyed()) {
                // MediaStore.createDeleteRequest deletes the approved rows itself.
                applyDeletedPhotos(approved);
            }
        } else if (pendingConsentMode == PENDING_CONSENT_RECOVERABLE) {
            if (resultCode != RESULT_OK || pendingConsentPhotos.isEmpty()) {
                clearPendingConsent();
                return;
            }
            final GalleryPhoto photo = pendingConsentPhotos.remove(0);
            if (!pendingRecoverableSenders.isEmpty()) {
                pendingRecoverableSenders.remove(0);
            }
            final ContentResolver resolver = getContentResolver();
            ioExecutor.execute(() -> {
                boolean deleted = false;
                try {
                    deleted = resolver.delete(photo.getUri(), null, null) > 0;
                } catch (RuntimeException error) {
                    Log.w(TAG, "Delete after user consent failed", error);
                }
                final boolean success = deleted;
                mainHandler.post(() -> {
                    if (isDestroyed()) {
                        return;
                    }
                    if (success) {
                        applyDeletedPhotos(Collections.singletonList(photo));
                    } else {
                        Toast.makeText(this, R.string.gallery_delete_failed,
                                Toast.LENGTH_SHORT).show();
                    }
                    if (pendingConsentMode == PENDING_CONSENT_RECOVERABLE) {
                        launchNextRecoverableDelete();
                    }
                });
            });
        }
    }

    private void launchNextRecoverableDelete() {
        if (pendingConsentPhotos.isEmpty() || pendingRecoverableSenders.isEmpty()) {
            clearPendingConsent();
            return;
        }
        pendingConsentMode = PENDING_CONSENT_RECOVERABLE;
        try {
            launchDeleteIntent(pendingRecoverableSenders.get(0));
        } catch (RuntimeException error) {
            Log.w(TAG, "Unable to launch recoverable delete consent", error);
            clearPendingConsent();
            Toast.makeText(this, R.string.gallery_delete_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void clearPendingConsent() {
        pendingConsentMode = PENDING_CONSENT_NONE;
        pendingConsentPhotos.clear();
        pendingRecoverableSenders.clear();
    }

    private void launchDeleteIntent(IntentSender sender) {
        deleteLauncher.launch(new IntentSenderRequest.Builder(sender).build());
    }

    /**
     * Applies one confirmed deletion batch to the grid/pager, exits selection mode, refreshes the
     * viewer and tells MainActivity when the newest album photo was among the deleted rows.
     */
    private void applyDeletedPhotos(List<GalleryPhoto> deleted) {
        if (deleted == null || deleted.isEmpty() || isDestroyed()) {
            return;
        }
        Set<Uri> deletedUris = new HashSet<>();
        for (GalleryPhoto photo : deleted) {
            deletedUris.add(photo.getUri());
        }
        GalleryPhoto currentDetail = getCurrentDetailPhoto();
        Uri currentDetailUri = currentDetail == null ? null : currentDetail.getUri();
        int oldDetailIndex = detailPager.getCurrentItem();
        boolean latestDeleted = !photos.isEmpty()
                && deletedUris.contains(photos.get(0).getUri());
        if (latestDeleted) {
            Intent result = new Intent();
            result.putExtra(EXTRA_LATEST_PHOTO_DELETED, true);
            setResult(RESULT_OK, result);
        }
        if (selectionState.isActive()) {
            exitSelectionMode();
        }
        int removed = 0;
        for (int i = photos.size() - 1; i >= 0; i--) {
            if (deletedUris.contains(photos.get(i).getUri())) {
                photos.remove(i);
                removed++;
            }
        }
        hideDevelopedPrompt();
        gridAdapter.submitPhotos(photos);
        pagerAdapter.submitPhotos(photos);
        boolean empty = photos.isEmpty();
        galleryEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        galleryGrid.setVisibility(empty ? View.GONE : View.VISIBLE);
        updateSelectionUi();

        if (detailVisible) {
            if (empty) {
                closeDetail();
            } else {
                int next = Math.min(Math.max(0, oldDetailIndex), photos.size() - 1);
                if (currentDetailUri != null && !deletedUris.contains(currentDetailUri)) {
                    for (int i = 0; i < photos.size(); i++) {
                        if (photos.get(i).getUri().equals(currentDetailUri)) {
                            next = i;
                            break;
                        }
                    }
                }
                detailPager.setCurrentItem(next, false);
                updateDetailForPosition(next);
            }
        }
        if (removed > 0) {
            String toast = removed == 1
                    ? getString(R.string.gallery_deleted_single)
                    : getString(R.string.gallery_deleted_multiple, removed);
            Toast.makeText(this, toast, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        loadGeneration++;
        infoGeneration++;
        clearPendingConsent();
        if (deleteDialog != null) {
            deleteDialog.setOnDismissListener(null);
            if (deleteDialog.isShowing()) {
                deleteDialog.dismiss();
            }
            deleteDialog = null;
        }
        if (gridAdapter != null) {
            gridAdapter.release();
        }
        if (dragSelectTouchListener != null && galleryGrid != null) {
            galleryGrid.removeOnItemTouchListener(dragSelectTouchListener);
            dragSelectTouchListener.release();
            dragSelectTouchListener = null;
        }
        if (pagerAdapter != null) {
            pagerAdapter.release();
        }
        if (detailPager != null) {
            detailPager.setAdapter(null);
        }
        if (galleryGrid != null) {
            galleryGrid.setAdapter(null);
        }
        if (ioExecutor != null) {
            ioExecutor.shutdownNow();
        }
        mainHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
