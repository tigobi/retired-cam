package com.example.retiredcam.ui;

import android.annotation.SuppressLint;
import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Handler;
import android.view.HapticFeedbackConstants;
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
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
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

    interface OnPhotoLongClickListener {
        void onPhotoLongClick(int position);
    }

    private final ContentResolver resolver;
    private final Executor executor;
    private final Handler mainHandler;
    private final OnPhotoClickListener clickListener;
    private final OnPhotoLongClickListener longClickListener;
    private static final Object PAYLOAD_SELECTION = new Object();
    private final AtomicBoolean active = new AtomicBoolean(true);
    private final List<GalleryPhoto> photos = new ArrayList<>();
    private final LinkedHashSet<Integer> selectedPositions = new LinkedHashSet<>();
    private boolean selectionMode;

    GalleryGridAdapter(ContentResolver resolver, Executor executor, Handler mainHandler,
                       OnPhotoClickListener clickListener,
                       OnPhotoLongClickListener longClickListener) {
        this.resolver = resolver;
        this.executor = executor;
        this.mainHandler = mainHandler;
        this.clickListener = clickListener;
        this.longClickListener = longClickListener;
    }

    @SuppressLint("NotifyDataSetChanged")
    void submitPhotos(List<GalleryPhoto> updated) {
        // The album is replaced/reordered as a whole after MediaStore refreshes, insertions and
        // deletions, so a full invalidation is intentional here.
        photos.clear();
        photos.addAll(updated);
        notifyDataSetChanged();
    }

    void setSelection(Set<Integer> selected, boolean selectionMode) {
        Set<Integer> previous = new HashSet<>(selectedPositions);
        boolean modeChanged = this.selectionMode != selectionMode;
        this.selectionMode = selectionMode;
        selectedPositions.clear();
        selectedPositions.addAll(selected);

        if (modeChanged) {
            if (!photos.isEmpty()) {
                notifyItemRangeChanged(0, photos.size(), PAYLOAD_SELECTION);
            }
            return;
        }
        Set<Integer> affected = new HashSet<>(previous);
        affected.addAll(selectedPositions);
        for (Integer position : affected) {
            if (position != null && position >= 0 && position < photos.size()) {
                notifyItemChanged(position, PAYLOAD_SELECTION);
            }
        }
    }

    void release() {
        active.set(false);
    }

    @NonNull
    @Override
    public PhotoViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View item = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_gallery_photo, parent, false);
        item.setContentDescription(parent.getContext().getString(R.string.cd_gallery_photo));
        return new PhotoViewHolder(item);
    }

    @Override
    public void onBindViewHolder(@NonNull PhotoViewHolder holder, int position, @NonNull List<Object> payloads) {
        if (!payloads.isEmpty() && payloads.contains(PAYLOAD_SELECTION)) {
            updateSelectionUi(holder, position);
            return;
        }
        onBindViewHolder(holder, position);
    }

    @Override
    public void onBindViewHolder(@NonNull PhotoViewHolder holder, int position) {
        GalleryPhoto photo = photos.get(position);
        Uri uri = photo.getUri();
        holder.requestUri = uri;
        holder.frameNumber.setText(String.format(Locale.US, "%02d", position + 1));
        holder.thumb.setImageDrawable(null);
        recycleBoundBitmap(holder);
        updateSelectionUi(holder, position);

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

    private void updateSelectionUi(PhotoViewHolder holder, int position) {
        if (!selectionMode) {
            holder.selectionBorder.setVisibility(View.GONE);
            holder.selectionBadge.setVisibility(View.GONE);
            holder.selectionEmptyBadge.setVisibility(View.GONE);
            return;
        }
        int order = selectionOrderOf(position);
        if (order > 0) {
            holder.selectionBorder.setVisibility(View.VISIBLE);
            holder.selectionBadge.setVisibility(View.VISIBLE);
            holder.selectionBadge.setText(String.valueOf(order));
            holder.selectionEmptyBadge.setVisibility(View.GONE);
        } else {
            holder.selectionBorder.setVisibility(View.GONE);
            holder.selectionBadge.setVisibility(View.GONE);
            holder.selectionEmptyBadge.setVisibility(View.VISIBLE);
        }
    }

    private int selectionOrderOf(int position) {
        int order = 1;
        for (Integer selected : selectedPositions) {
            if (selected != null && selected == position) {
                return order;
            }
            order++;
        }
        return -1;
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
        final View selectionBorder;
        final TextView selectionBadge;
        final View selectionEmptyBadge;
        Uri requestUri;
        Bitmap boundBitmap;

        PhotoViewHolder(@NonNull View itemView) {
            super(itemView);
            thumb = itemView.findViewById(R.id.gridThumb);
            frameNumber = itemView.findViewById(R.id.gridFrameNumber);
            selectionBorder = itemView.findViewById(R.id.gridSelectionBorder);
            selectionBadge = itemView.findViewById(R.id.gridSelectionBadge);
            selectionEmptyBadge = itemView.findViewById(R.id.gridSelectionEmptyBadge);
            itemView.setOnClickListener(v -> {
                int position = getBindingAdapterPosition();
                if (position != RecyclerView.NO_POSITION && position < photos.size()) {
                    clickListener.onPhotoClick(position);
                }
            });
            itemView.setOnLongClickListener(v -> {
                int position = getBindingAdapterPosition();
                if (position == RecyclerView.NO_POSITION || position >= photos.size()) {
                    return false;
                }
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                longClickListener.onPhotoLongClick(position);
                return true;
            });
        }
    }
}
