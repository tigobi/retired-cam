package com.example.retiredcam.camera;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;

import java.util.ArrayList;
import java.util.List;

/**
 * Queries Retired Camera's MediaStore album, newest first.
 */
public final class PhotoRepository {
    private PhotoRepository() {
    }

    public static List<GalleryPhoto> queryAlbum(ContentResolver resolver) {
        List<GalleryPhoto> photos = new ArrayList<>();
        Uri collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        String[] projection = {
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.DATE_TAKEN
        };
        String selection = MediaStore.Images.Media.RELATIVE_PATH + " LIKE ?";
        String[] selectionArgs = {MediaStoreSaver.ALBUM_PATH + "/%"};
        String sortOrder = MediaStore.Images.Media.DATE_ADDED + " DESC, "
                + MediaStore.Images.Media._ID + " DESC";

        try (Cursor cursor = resolver.query(collection, projection, selection, selectionArgs, sortOrder)) {
            if (cursor == null) {
                return photos;
            }
            int idColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID);
            int nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME);
            int addedColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED);
            int takenColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN);
            while (cursor.moveToNext()) {
                long id = cursor.getLong(idColumn);
                String displayName = cursor.getString(nameColumn);
                long dateAddedSeconds = cursor.getLong(addedColumn);
                long dateTakenMillis = cursor.isNull(takenColumn) ? 0L : cursor.getLong(takenColumn);
                long dateMillis = dateTakenMillis > 0L ? dateTakenMillis : dateAddedSeconds * 1000L;
                Uri uri = ContentUris.withAppendedId(collection, id);
                photos.add(new GalleryPhoto(id, uri, displayName, dateMillis));
            }
        }
        return photos;
    }
}
