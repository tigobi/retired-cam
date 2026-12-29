package com.example.retiredcam.ui;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.Size;

import java.io.IOException;
import java.io.InputStream;

/**
 * Bounded-memory decoding helpers for gallery thumbnails and detail pages.
 */
final class GalleryImageLoader {
    static final int THUMBNAIL_MAX_PX = 320;
    static final int DETAIL_MAX_PX = 1280;

    private GalleryImageLoader() {
    }

    static Bitmap loadThumbnail(ContentResolver resolver, Uri uri) {
        try {
            Bitmap thumbnail = resolver.loadThumbnail(uri, new Size(THUMBNAIL_MAX_PX, THUMBNAIL_MAX_PX), null);
            if (thumbnail != null) {
                return thumbnail;
            }
        } catch (IOException | RuntimeException ignored) {
            // Fall through to a bounded BitmapFactory decode.
        }
        return decodeSampled(resolver, uri, THUMBNAIL_MAX_PX, Bitmap.Config.RGB_565);
    }

    static Bitmap decodeSampled(ContentResolver resolver, Uri uri, int maxDimension, Bitmap.Config config) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream input = resolver.openInputStream(uri)) {
            if (input == null) {
                return null;
            }
            BitmapFactory.decodeStream(input, null, bounds);
        } catch (IOException | RuntimeException error) {
            return null;
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null;
        }

        int sampleSize = 1;
        int largest = Math.max(bounds.outWidth, bounds.outHeight);
        while (largest / sampleSize > maxDimension) {
            sampleSize *= 2;
        }

        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize;
        options.inPreferredConfig = config;
        try (InputStream input = resolver.openInputStream(uri)) {
            if (input == null) {
                return null;
            }
            return BitmapFactory.decodeStream(input, null, options);
        } catch (IOException | RuntimeException error) {
            return null;
        }
    }
}
