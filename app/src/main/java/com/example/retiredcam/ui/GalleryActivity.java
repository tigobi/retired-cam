package com.example.retiredcam.ui;

import android.app.RecoverableSecurityException;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentResolver;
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
import com.example.retiredcam.camera.GalleryPhoto;
import com.example.retiredcam.camera.PhotoExif;
import com.example.retiredcam.camera.PhotoRepository;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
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

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final List<GalleryPhoto> photos = new ArrayList<>();
    private ExecutorService ioExecutor;

    private RecyclerView galleryGrid;
    private TextView galleryCount;
    private View galleryEmpty;
    private View detailContainer;
    private ViewPager2 detailPager;
    private ProgressBar detailProgress;
    private TextView detailCounter;
    private TextView detailStyle;
    private TextView detailDate;

    private GalleryGridAdapter gridAdapter;
    private GalleryPagerAdapter pagerAdapter;
    private ActivityResultLauncher<IntentSenderRequest> deleteLauncher;
    private Uri pendingDeleteUri;
    private boolean detailVisible;
    private int loadGeneration;
    private int infoGeneration;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_gallery);

        ioExecutor = Executors.newFixedThreadPool(3);
        bindViews();
        applyInsets();
        registerDeleteLauncher();

        galleryGrid.setLayoutManager(new GridLayoutManager(this, GRID_COLUMNS));
        galleryGrid.setHasFixedSize(true);
        gridAdapter = new GalleryGridAdapter(
                getContentResolver(), ioExecutor, mainHandler, this::openDetail);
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

        findViewById(R.id.galleryBackButton).setOnClickListener(v -> finish());
        ((ImageButton) findViewById(R.id.detailCloseButton)).setOnClickListener(v -> closeDetail());
        findViewById(R.id.detailShareButton).setOnClickListener(v -> shareCurrentPhoto());
        findViewById(R.id.detailOpenButton).setOnClickListener(v -> openCurrentPhotoExternally());
        findViewById(R.id.detailDeleteButton).setOnClickListener(v -> deleteCurrentPhoto());

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (detailVisible) {
                    closeDetail();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    private void bindViews() {
        galleryGrid = findViewById(R.id.galleryGrid);
        galleryCount = findViewById(R.id.galleryCount);
        galleryEmpty = findViewById(R.id.galleryEmpty);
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
        photos.clear();
        photos.addAll(loaded);
        gridAdapter.submitPhotos(photos);
        pagerAdapter.submitPhotos(photos);

        galleryCount.setText(getString(R.string.gallery_count_format, photos.size()));
        boolean empty = photos.isEmpty();
        galleryEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        galleryGrid.setVisibility(empty ? View.GONE : View.VISIBLE);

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
                detailStyle.setText(getString(R.string.gallery_style_format, metadata.getStyleLabel()));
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
        gridAdapter.submitPhotos(photos);
        pagerAdapter.submitPhotos(photos);
        galleryCount.setText(getString(R.string.gallery_count_format, photos.size()));
        boolean empty = photos.isEmpty();
        galleryEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        galleryGrid.setVisibility(empty ? View.GONE : View.VISIBLE);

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
