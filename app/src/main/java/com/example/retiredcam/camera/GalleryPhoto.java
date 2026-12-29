package com.example.retiredcam.camera;

import android.net.Uri;

import java.util.Objects;

/**
 * Immutable metadata for one frame in the Retired Camera MediaStore roll.
 */
public final class GalleryPhoto {
    private final long id;
    private final Uri uri;
    private final String displayName;
    private final long dateMillis;

    public GalleryPhoto(long id, Uri uri, String displayName, long dateMillis) {
        this.id = id;
        this.uri = Objects.requireNonNull(uri, "uri");
        this.displayName = displayName == null ? "" : displayName;
        this.dateMillis = dateMillis;
    }

    public long getId() {
        return id;
    }

    public Uri getUri() {
        return uri;
    }

    public String getDisplayName() {
        return displayName;
    }

    public long getDateMillis() {
        return dateMillis;
    }
}
