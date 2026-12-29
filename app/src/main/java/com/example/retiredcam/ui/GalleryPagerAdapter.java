package com.example.retiredcam.ui;

import android.annotation.SuppressLint;
import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Handler;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.retiredcam.R;
import com.example.retiredcam.camera.GalleryPhoto;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * ViewPager2 page adapter for fullscreen detail viewing. Images are downsampled to 1280 px max;
 * recycled pages immediately release their bitmap and stale async results are discarded.
 */
final class GalleryPagerAdapter extends RecyclerView.Adapter<GalleryPagerAdapter.PageViewHolder> {

    interface OnPageLoadListener {
        void onPageLoadStarted(Uri uri);

        void onPageLoadFinished(Uri uri);
    }

    private final ContentResolver resolver;
    private final Executor executor;
    private final Handler mainHandler;
    private final OnPageLoadListener loadListener;
    private final AtomicBoolean active = new AtomicBoolean(true);
    private final List<GalleryPhoto> photos = new ArrayList<>();
    private final Set<Uri> loadedUris = new HashSet<>();

    GalleryPagerAdapter(ContentResolver resolver, Executor executor, Handler mainHandler,
                       OnPageLoadListener loadListener) {
        this.resolver = resolver;
        this.executor = executor;
        this.mainHandler = mainHandler;
        this.loadListener = loadListener;
    }

    @SuppressLint("NotifyDataSetChanged")
    void submitPhotos(List<GalleryPhoto> updated) {
        // MediaStore refreshes can insert, delete or reorder several frames at once.
        loadedUris.clear();
        photos.clear();
        photos.addAll(updated);
        notifyDataSetChanged();
    }

    boolean isLoaded(Uri uri) {
        return loadedUris.contains(uri);
    }

    void release() {
        active.set(false);
        loadedUris.clear();
    }

    @NonNull
    @Override
    public PageViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        FrameLayout root = new FrameLayout(parent.getContext());
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ImageView image = new ImageView(parent.getContext());
        FrameLayout.LayoutParams imageParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        imageParams.gravity = Gravity.CENTER;
        image.setLayoutParams(imageParams);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setBackgroundColor(Color.BLACK);
        image.setContentDescription(parent.getContext().getString(R.string.cd_gallery_photo));
        root.addView(image);
        return new PageViewHolder(root, image);
    }

    @Override
    public void onBindViewHolder(@NonNull PageViewHolder holder, int position) {
        GalleryPhoto photo = photos.get(position);
        Uri uri = photo.getUri();
        holder.requestUri = uri;
        holder.image.setImageDrawable(null);
        recycleBoundBitmap(holder);
        loadedUris.remove(uri);
        // Post so the activity never changes ProgressBar visibility inside RecyclerView layout.
        mainHandler.post(() -> {
            if (active.get() && uri.equals(holder.requestUri)) {
                loadListener.onPageLoadStarted(uri);
            }
        });

        final int boundPosition = position;
        executor.execute(() -> {
            Bitmap decoded = GalleryImageLoader.decodeSampled(
                    resolver, uri, GalleryImageLoader.DETAIL_MAX_PX, Bitmap.Config.ARGB_8888);
            mainHandler.post(() -> {
                if (!active.get()) {
                    recycle(decoded);
                    return;
                }
                int currentPosition = holder.getBindingAdapterPosition();
                boolean stillWanted = currentPosition == boundPosition
                        && currentPosition >= 0 && currentPosition < photos.size()
                        && uri.equals(holder.requestUri)
                        && uri.equals(photos.get(currentPosition).getUri());
                if (stillWanted) {
                    recycleBoundBitmap(holder);
                    holder.boundBitmap = decoded;
                    if (decoded != null) {
                        holder.image.setImageBitmap(decoded);
                    }
                } else {
                    recycle(decoded);
                }
                if (uri.equals(holder.requestUri)) {
                    loadedUris.add(uri);
                    loadListener.onPageLoadFinished(uri);
                }
            });
        });
    }

    @Override
    public void onViewRecycled(@NonNull PageViewHolder holder) {
        if (holder.requestUri != null) {
            loadedUris.remove(holder.requestUri);
        }
        holder.requestUri = null;
        holder.image.setImageDrawable(null);
        recycleBoundBitmap(holder);
        super.onViewRecycled(holder);
    }

    @Override
    public int getItemCount() {
        return photos.size();
    }

    private static void recycleBoundBitmap(PageViewHolder holder) {
        if (holder.boundBitmap != null) {
            recycle(holder.boundBitmap);
            holder.boundBitmap = null;
        }
    }

    private static void recycle(Bitmap bitmap) {
        if (bitmap != null && !bitmap.isRecycled()) {
            bitmap.recycle();
        }
    }

    static final class PageViewHolder extends RecyclerView.ViewHolder {
        final ImageView image;
        Uri requestUri;
        Bitmap boundBitmap;

        PageViewHolder(@NonNull FrameLayout itemView, ImageView image) {
            super(itemView);
            this.image = image;
        }
    }
}
