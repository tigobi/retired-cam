package com.example.retiredcam.ui;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Handler;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.retiredcam.R;
import com.example.retiredcam.camera.GalleryPhoto;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Three-column grid adapter. Every thumbnail is loaded off the main thread as a small bounded
 * bitmap; results are discarded if the holder has been rebound or the adapter released.
 */
final class GalleryGridAdapter extends RecyclerView.Adapter<GalleryGridAdapter.PhotoViewHolder> {

    interface OnPhotoClickListener {
        void onPhotoClick(int position);
    }

    private final ContentResolver resolver;
    private final Executor executor;
    private final Handler mainHandler;
    private final OnPhotoClickListener clickListener;
    private final AtomicBoolean active = new AtomicBoolean(true);
    private final List<GalleryPhoto> photos = new ArrayList<>();

    GalleryGridAdapter(ContentResolver resolver, Executor executor, Handler mainHandler,
                       OnPhotoClickListener clickListener) {
        this.resolver = resolver;
        this.executor = executor;
        this.mainHandler = mainHandler;
        this.clickListener = clickListener;
    }

    void submitPhotos(List<GalleryPhoto> updated) {
        photos.clear();
        photos.addAll(updated);
        notifyDataSetChanged();
    }

    void release() {
        active.set(false);
    }

    @NonNull
    @Override
    public PhotoViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View item = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_gallery_photo, parent, false);
        return new PhotoViewHolder(item);
    }

    @Override
    public void onBindViewHolder(@NonNull PhotoViewHolder holder, int position) {
        GalleryPhoto photo = photos.get(position);
        Uri uri = photo.getUri();
        holder.requestUri = uri;
        holder.frameNumber.setText(String.format(Locale.US, "%02d", position + 1));
        holder.thumb.setImageDrawable(null);
        recycleBoundBitmap(holder);

        final int boundPosition = position;
        executor.execute(() -> {
            Bitmap thumbnail = GalleryImageLoader.loadThumbnail(resolver, uri);
            mainHandler.post(() -> {
                if (!active.get()) {
                    recycle(thumbnail);
                    return;
                }
                int currentPosition = holder.getBindingAdapterPosition();
                boolean stillWanted = currentPosition == boundPosition
                        && currentPosition >= 0 && currentPosition < photos.size()
                        && uri.equals(holder.requestUri)
                        && uri.equals(photos.get(currentPosition).getUri());
                if (stillWanted) {
                    recycleBoundBitmap(holder);
                    holder.boundBitmap = thumbnail;
                    if (thumbnail != null) {
                        holder.thumb.setImageBitmap(thumbnail);
                    }
                } else {
                    recycle(thumbnail);
                }
            });
        });
    }

    @Override
    public void onViewRecycled(@NonNull PhotoViewHolder holder) {
        holder.requestUri = null;
        holder.thumb.setImageDrawable(null);
        recycleBoundBitmap(holder);
        super.onViewRecycled(holder);
    }

    @Override
    public int getItemCount() {
        return photos.size();
    }

    private static void recycleBoundBitmap(PhotoViewHolder holder) {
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

    final class PhotoViewHolder extends RecyclerView.ViewHolder {
        final ImageView thumb;
        final TextView frameNumber;
        Uri requestUri;
        Bitmap boundBitmap;

        PhotoViewHolder(@NonNull View itemView) {
            super(itemView);
            thumb = itemView.findViewById(R.id.gridThumb);
            frameNumber = itemView.findViewById(R.id.gridFrameNumber);
            itemView.setOnClickListener(v -> {
                int position = getBindingAdapterPosition();
                if (position != RecyclerView.NO_POSITION && position < photos.size()) {
                    clickListener.onPhotoClick(position);
                }
            });
        }
    }
}
