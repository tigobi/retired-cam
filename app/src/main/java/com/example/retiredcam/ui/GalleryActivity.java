package com.example.retiredcam.ui;

import android.app.RecoverableSecurityException;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentSender;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Log;
import android.view.View;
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

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Matte-dark in-app roll: newest-first three-column MediaStore grid and fullscreen ViewPager2
 * detail viewer with EXIF style label, share, delete and external-open actions.
 */
public class GalleryActivity extends AppCompatActivity {
    private static final String TAG = "RetiredGallery";
    private static final int GRID_COLUMNS = 3;
    public static final String EXTRA_DEVELOPED_COUNT = "extra_developed_count";
    public static final String EXTRA_COLLAGE_PROMPT = "extra_collage_prompt";

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final List<GalleryPhoto> photos = new ArrayList<>();
    private ExecutorService ioExecutor;

    private RecyclerView galleryGrid;
    private TextView galleryTitle;
    private TextView galleryCount;
    private TextView galleryCollageButton;
    private TextView galleryCreateCollageButton;
    private View collageActionBar;
    private TextView collageThemeDark;
    private TextView collageThemePaper;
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
    private ActivityResultLauncher<IntentSenderRequest> deleteLauncher;
    private final LinkedHashSet<Integer> selectedPositions = new LinkedHashSet<>();
    private Uri pendingDeleteUri;
    private Uri pendingOpenDetailUri;
    private boolean detailVisible;
    private boolean selectionMode;
    private boolean generatingCollage;
    private CollageTheme collageTheme = CollageTheme.DARK;
    private int pendingDevelopedPromptCount;
    private int developedRollFrameCount;
    private int loadGeneration;
    private int infoGeneration;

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
        findViewById(R.id.detailDeleteButton).setOnClickListener(v -> deleteCurrentPhoto());
        galleryCollageButton.setOnClickListener(v -> onCollageActionClicked());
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
        galleryCollageButton = findViewById(R.id.galleryCollageButton);
        galleryCreateCollageButton = findViewById(R.id.galleryCreateCollageButton);
        collageActionBar = findViewById(R.id.collageActionBar);
        collageThemeDark = findViewById(R.id.collageThemeDark);
        collageThemePaper = findViewById(R.id.collageThemePaper);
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
    }

    private void applyInsets() {
        View root = findViewById(R.id.galleryRoot);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return windowInsets;
        });
    }

    private void registerDeleteLauncher() {
        deleteLauncher = registerForActivityResult(
                new ActivityResultContracts.StartIntentSenderForResult(),
                result -> {
                    Uri uri = pendingDeleteUri;
                    pendingDeleteUri = null;
                    if (result.getResultCode() != RESULT_OK || uri == null) {
                        return;
                    }
                    try {
                        int deleted = getContentResolver().delete(uri, null, null);
                        if (deleted > 0) {
                            onPhotoDeleted(uri);
                        } else {
                            Toast.makeText(this, R.string.gallery_delete_failed, Toast.LENGTH_SHORT).show();
                        }
                    } catch (RuntimeException error) {
                        Log.w(TAG, "Delete after user approval failed", error);
                        Toast.makeText(this, R.string.gallery_delete_failed, Toast.LENGTH_SHORT).show();
                    }
                });
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadPhotos();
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
        if (selectionMode) {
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
        } else if (selectionMode) {
            exitSelectionMode();
        } else {
            finish();
        }
    }

    private void onGridPhotoClicked(int position) {
        if (selectionMode) {
            toggleSelection(position);
        } else {
            openDetail(position);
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

    private void enterSelectionMode() {
        if (photos.size() < 4) {
            Toast.makeText(this, R.string.collage_need_four, Toast.LENGTH_SHORT).show();
            return;
        }
        hideDevelopedPrompt();
        selectionMode = true;
        selectedPositions.clear();
        gridAdapter.setSelection(selectedPositions, true);
        updateSelectionUi();
    }

    private void exitSelectionMode() {
        selectionMode = false;
        selectedPositions.clear();
        if (gridAdapter != null) {
            gridAdapter.setSelection(selectedPositions, false);
        }
        updateSelectionUi();
    }

    private void toggleSelection(int position) {
        if (position < 0 || position >= photos.size()) {
            return;
        }
        if (selectedPositions.contains(position)) {
            selectedPositions.remove(position);
        } else {
            if (selectedPositions.size() >= 6) {
                Toast.makeText(this, R.string.collage_max_six, Toast.LENGTH_SHORT).show();
                return;
            }
            selectedPositions.add(position);
        }
        gridAdapter.setSelection(selectedPositions, selectionMode);
        updateSelectionUi();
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
        boolean selectionActive = selectionMode;
        if (selectionActive) {
            galleryTitle.setText(R.string.collage_select_title);
            galleryCount.setText(getString(R.string.collage_count_format, selectedPositions.size()));
            galleryCollageButton.setText(R.string.collage_latest);
            collageActionBar.setVisibility(View.VISIBLE);
            boolean ready = selectedPositions.size() >= 4 && !generatingCollage;
            galleryCreateCollageButton.setEnabled(!generatingCollage);
            galleryCreateCollageButton.setAlpha(
                    generatingCollage ? 0.35f : (ready ? 1f : 0.45f));
        } else {
            galleryTitle.setText(R.string.gallery_title);
            galleryCount.setText(getString(R.string.gallery_count_format, photos.size()));
            galleryCollageButton.setText(R.string.collage_action);
            collageActionBar.setVisibility(View.GONE);
        }
        galleryCollageButton.setEnabled(!generatingCollage);
        galleryCollageButton.setAlpha(generatingCollage ? 0.35f : 1f);
    }

    private void onCollageActionClicked() {
        if (generatingCollage) {
            return;
        }
        if (selectionMode) {
            generateFromLatest();
        } else {
            enterSelectionMode();
        }
    }

    private void generateFromLatest() {
        if (photos.size() < 4) {
            Toast.makeText(this, R.string.collage_need_four, Toast.LENGTH_SHORT).show();
            return;
        }
        int end = Math.min(6, photos.size());
        generateCollage(new ArrayList<>(photos.subList(0, end)));
    }

    private void generateFromSelection() {
        if (selectedPositions.size() < 4) {
            Toast.makeText(this, R.string.collage_need_four, Toast.LENGTH_SHORT).show();
            return;
        }
        List<GalleryPhoto> chosen = new ArrayList<>();
        for (Integer position : selectedPositions) {
            if (position != null && position >= 0 && position < photos.size()) {
                chosen.add(photos.get(position));
            }
        }
        if (chosen.size() < 4 || chosen.size() > 6) {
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
        if (selectionMode) {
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
        Uri uri = photo.getUri();
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("image/jpeg");
        send.putExtra(Intent.EXTRA_STREAM, uri);
        send.setClipData(ClipData.newRawUri("photo", uri));
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(Intent.createChooser(send, getString(R.string.gallery_share_chooser)));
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

    private void deleteCurrentPhoto() {
        GalleryPhoto photo = getCurrentDetailPhoto();
        if (photo == null) {
            return;
        }
        Uri uri = photo.getUri();
        pendingDeleteUri = uri;
        ContentResolver resolver = getContentResolver();
        try {
            int deleted = resolver.delete(uri, null, null);
            if (deleted > 0) {
                pendingDeleteUri = null;
                onPhotoDeleted(uri);
            } else {
                pendingDeleteUri = null;
                Toast.makeText(this, R.string.gallery_delete_failed, Toast.LENGTH_SHORT).show();
            }
        } catch (RecoverableSecurityException recoverable) {
            // API 29+: the owning app must hand the user-action intent to the system consent UI.
            try {
                launchDeleteIntent(recoverable.getUserAction().getActionIntent().getIntentSender());
            } catch (RuntimeException error) {
                pendingDeleteUri = null;
                Log.w(TAG, "Unable to launch recoverable delete consent", error);
                Toast.makeText(this, R.string.gallery_delete_failed, Toast.LENGTH_SHORT).show();
            }
        } catch (SecurityException security) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    IntentSender sender = MediaStore.createDeleteRequest(
                            resolver, Collections.singletonList(uri)).getIntentSender();
                    launchDeleteIntent(sender);
                } catch (RuntimeException error) {
                    pendingDeleteUri = null;
                    Log.w(TAG, "Unable to create system delete request", error);
                    Toast.makeText(this, R.string.gallery_delete_failed, Toast.LENGTH_SHORT).show();
                }
            } else {
                pendingDeleteUri = null;
                Log.w(TAG, "Delete denied without a recoverable user action", security);
                Toast.makeText(this, R.string.gallery_delete_failed, Toast.LENGTH_SHORT).show();
            }
        } catch (RuntimeException error) {
            pendingDeleteUri = null;
            Log.w(TAG, "Delete failed", error);
            Toast.makeText(this, R.string.gallery_delete_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void launchDeleteIntent(IntentSender sender) {
        deleteLauncher.launch(new IntentSenderRequest.Builder(sender).build());
    }

    private void onPhotoDeleted(Uri deletedUri) {
        int index = -1;
        for (int i = 0; i < photos.size(); i++) {
            if (photos.get(i).getUri().equals(deletedUri)) {
                index = i;
                break;
            }
        }
        if (index < 0) {
            loadPhotos();
            return;
        }
        int currentDetailIndex = detailPager.getCurrentItem();
        photos.remove(index);
        hideDevelopedPrompt();
        if (selectionMode) {
            exitSelectionMode();
        }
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
                int next = Math.max(0, Math.min(currentDetailIndex, photos.size() - 1));
                detailPager.setCurrentItem(next, false);
                updateDetailForPosition(next);
            }
        }
    }

    @Override
    protected void onDestroy() {
        loadGeneration++;
        infoGeneration++;
        if (gridAdapter != null) {
            gridAdapter.release();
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
