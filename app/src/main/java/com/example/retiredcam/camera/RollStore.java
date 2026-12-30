package com.example.retiredcam.camera;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.Log;

import androidx.exifinterface.media.ExifInterface;

import com.example.retiredcam.logic.FilmStyle;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Private storage for ROLL 12 frames: JPEGs live in filesDir/active_roll with a JSON manifest,
 * mirrored by SharedPreferences state. Frames are exported to MediaStore only on DEVELOP.
 */
public final class RollStore {
    public static final int ROLL_CAPACITY = 12;
    private static final String TAG = "RollStore";
    private static final String ROLL_DIR_NAME = "active_roll";
    private static final String MANIFEST_NAME = "roll.json";
    private static final String PREFS_NAME = "retired_roll_store";
    private static final String KEY_PENDING_COUNT = "pending_count";
    private static final String EXIF_DATE_PATTERN = "yyyy:MM:dd HH:mm:ss";

    private final Context appContext;
    private final File rollDir;
    private final SharedPreferences prefs;

    public RollStore(Context context) {
        appContext = context.getApplicationContext();
        rollDir = new File(appContext.getFilesDir(), ROLL_DIR_NAME);
        prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public synchronized List<RollFrame> loadFrames() {
        List<RollFrame> frames = new ArrayList<>();
        File manifest = new File(rollDir, MANIFEST_NAME);
        if (!manifest.isFile()) {
            updateCountPreference(0);
            return frames;
        }
        try {
            String json = new String(Files.readAllBytes(manifest.toPath()), StandardCharsets.UTF_8);
            org.json.JSONObject root = new org.json.JSONObject(json);
            org.json.JSONArray array = root.optJSONArray("frames");
            if (array != null) {
                for (int i = 0; i < array.length(); i++) {
                    org.json.JSONObject item = array.optJSONObject(i);
                    if (item == null) {
                        continue;
                    }
                    String fileName = item.optString("file", "");
                    String rawStyleTag = item.optString("style", "");
                    long timestamp = item.optLong("timestamp", 0L);
                    File frameFile = new File(rollDir, fileName);
                    if (!fileName.isEmpty() && !rawStyleTag.isEmpty()
                            && frameFile.isFile() && frameFile.length() > 0L) {
                        FilmStyle mapped = FilmStyle.fromStoredName(rawStyleTag);
                        String styleTag = mapped != null ? mapped.name() : rawStyleTag;
                        String fallbackModel = mapped != null
                                ? mapped.getExifCameraModel() : MediaStoreSaver.EXIF_MODEL;
                        int fallbackFocal = mapped != null ? mapped.getNativeFocalLengthMm() : 0;
                        String exifModel = item.optString("model", "");
                        if (exifModel == null || exifModel.isEmpty()) {
                            exifModel = fallbackModel;
                        }
                        int focalLength35mm = item.optInt("focal", 0);
                        if (focalLength35mm <= 0) {
                            focalLength35mm = fallbackFocal;
                        }
                        frames.add(new RollFrame(
                                fileName, styleTag, timestamp, exifModel, focalLength35mm));
                    }
                }
            }
        } catch (IOException | org.json.JSONException | RuntimeException error) {
            Log.w(TAG, "Unable to read active roll manifest", error);
        }
        updateCountPreference(frames.size());
        return frames;
    }

    public synchronized int count() {
        return loadFrames().size();
    }

    /**
     * Writes a processed frame into private active-roll storage, tags its EXIF style, and updates
     * the JSON manifest. Caller retains ownership of the bitmap.
     */
    public synchronized RollFrame saveFrame(Bitmap processed, String styleTag, long timestampMillis)
            throws IOException {
        FilmStyle mapped = FilmStyle.fromStoredName(styleTag);
        String model = mapped != null ? mapped.getExifCameraModel() : MediaStoreSaver.EXIF_MODEL;
        int focal = mapped != null ? mapped.getNativeFocalLengthMm() : 0;
        return saveFrame(processed, styleTag, timestampMillis, model, focal);
    }

    public synchronized RollFrame saveFrame(Bitmap processed, String styleTag, long timestampMillis,
                                            String exifModel, int focalLength35mm)
            throws IOException {
        FilmStyle mapped = FilmStyle.fromStoredName(styleTag);
        String canonicalStyleTag = mapped != null ? mapped.name() : styleTag;
        String canonicalModel = exifModel == null || exifModel.isEmpty()
                ? (mapped != null ? mapped.getExifCameraModel() : MediaStoreSaver.EXIF_MODEL)
                : exifModel;
        int canonicalFocal = focalLength35mm > 0
                ? focalLength35mm
                : (mapped != null ? mapped.getNativeFocalLengthMm() : 0);
        ensureRollDirectory();
        List<RollFrame> frames = loadFrames();
        if (frames.size() >= ROLL_CAPACITY) {
            throw new IOException("ROLL 12 is already full");
        }
        String fileName = String.format(Locale.US, "frame_%02d_%d.jpg", frames.size() + 1, timestampMillis);
        File temp = new File(rollDir, fileName + ".tmp");
        File destination = new File(rollDir, fileName);
        boolean renamed = false;
        try {
            try (FileOutputStream output = new FileOutputStream(temp)) {
                if (!processed.compress(Bitmap.CompressFormat.JPEG,
                        FilmProcessor.OUTPUT_JPEG_QUALITY, output)) {
                    throw new IOException("Roll frame JPEG compression failed");
                }
                output.flush();
            }
            Date captureDate = new Date(timestampMillis);
            ExifInterface exif = new ExifInterface(temp.getAbsolutePath());
            exif.setAttribute(ExifInterface.TAG_MAKE, MediaStoreSaver.EXIF_MAKE);
            exif.setAttribute(ExifInterface.TAG_MODEL, canonicalModel);
            exif.setAttribute(ExifInterface.TAG_USER_COMMENT, canonicalStyleTag);
            if (canonicalFocal > 0) {
                exif.setAttribute(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
                        Integer.toString(canonicalFocal));
            }
            exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL,
                    new SimpleDateFormat(EXIF_DATE_PATTERN, Locale.US).format(captureDate));
            exif.saveAttributes();

            if (destination.exists() && !destination.delete()) {
                throw new IOException("Unable to replace stale roll frame");
            }
            if (!temp.renameTo(destination)) {
                throw new IOException("Unable to finalize roll frame");
            }
            renamed = true;
            RollFrame frame = new RollFrame(
                    fileName, canonicalStyleTag, timestampMillis, canonicalModel, canonicalFocal);
            frames.add(frame);
            persistFrames(frames);
            return frame;
        } catch (IOException | RuntimeException error) {
            if (temp.exists() && !temp.delete()) {
                Log.w(TAG, "Unable to clean roll temp file");
            }
            if (renamed && destination.exists() && !destination.delete()) {
                Log.w(TAG, "Unable to remove uncommitted roll frame");
            }
            throw new IOException("Unable to persist active roll frame", error);
        }
    }

    /**
     * Exports every pending frame to MediaStore in capture order. Each exported frame is removed
     * from the private roll as soon as it is safely published, so a retry cannot duplicate it.
     */
    public synchronized List<Uri> exportAllToMediaStore(Context context) throws IOException {
        Context exportContext = context.getApplicationContext();
        List<RollFrame> frames = loadFrames();
        List<Uri> exported = new ArrayList<>();
        List<RollFrame> remaining = new ArrayList<>(frames);
        for (RollFrame frame : frames) {
            File file = new File(rollDir, frame.getFileName());
            Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath());
            if (bitmap == null) {
                throw new IOException("Unable to decode pending roll frame: " + frame.getFileName());
            }
            try {
                Uri uri = MediaStoreSaver.saveTagged(
                        exportContext, bitmap, frame.getStyleTag(), frame.getTimestampMillis(),
                        frame.getExifModel(), frame.getFocalLength35mm());
                exported.add(uri);
            } finally {
                if (!bitmap.isRecycled()) {
                    bitmap.recycle();
                }
            }
            remaining.remove(frame);
            if (file.exists() && !file.delete()) {
                Log.w(TAG, "Exported frame remains in private roll: " + frame.getFileName());
            }
            persistFrames(remaining);
        }
        clear();
        return exported;
    }

    public synchronized void clear() {
        if (rollDir.isDirectory()) {
            File[] files = rollDir.listFiles();
            if (files != null) {
                for (File file : files) {
                    if (!file.delete()) {
                        Log.w(TAG, "Unable to delete roll file: " + file.getName());
                    }
                }
            }
        }
        updateCountPreference(0);
    }

    private void ensureRollDirectory() throws IOException {
        if (!rollDir.isDirectory() && !rollDir.mkdirs()) {
            throw new IOException("Unable to create private active roll directory");
        }
    }

    private void persistFrames(List<RollFrame> frames) throws IOException {
        ensureRollDirectory();
        File temp = new File(rollDir, MANIFEST_NAME + ".tmp");
        File destination = new File(rollDir, MANIFEST_NAME);
        try {
            org.json.JSONObject root = new org.json.JSONObject();
            root.put("version", 2);
            org.json.JSONArray array = new org.json.JSONArray();
            for (RollFrame frame : frames) {
                org.json.JSONObject item = new org.json.JSONObject();
                item.put("file", frame.getFileName());
                item.put("style", frame.getStyleTag());
                item.put("timestamp", frame.getTimestampMillis());
                item.put("model", frame.getExifModel());
                item.put("focal", frame.getFocalLength35mm());
                array.put(item);
            }
            root.put("frames", array);
            byte[] bytes = root.toString().getBytes(StandardCharsets.UTF_8);
            try (FileOutputStream output = new FileOutputStream(temp)) {
                output.write(bytes);
                output.flush();
            }
            if (destination.exists() && !destination.delete()) {
                throw new IOException("Unable to replace roll manifest");
            }
            if (!temp.renameTo(destination)) {
                throw new IOException("Unable to finalize roll manifest");
            }
            updateCountPreference(frames.size());
        } catch (org.json.JSONException error) {
            throw new IOException("Unable to serialize roll manifest", error);
        } finally {
            if (temp.exists() && !temp.delete()) {
                Log.w(TAG, "Unable to remove roll manifest temp file");
            }
        }
    }

    private void updateCountPreference(int count) {
        if (prefs.getInt(KEY_PENDING_COUNT, -1) != count) {
            prefs.edit().putInt(KEY_PENDING_COUNT, count).apply();
        }
    }

    public static final class RollFrame {
        private final String fileName;
        private final String styleTag;
        private final long timestampMillis;
        private final String exifModel;
        private final int focalLength35mm;

        RollFrame(String fileName, String styleTag, long timestampMillis,
                  String exifModel, int focalLength35mm) {
            this.fileName = fileName;
            this.styleTag = styleTag;
            this.timestampMillis = timestampMillis;
            this.exifModel = exifModel;
            this.focalLength35mm = focalLength35mm;
        }

        public String getFileName() {
            return fileName;
        }

        public String getStyleTag() {
            return styleTag;
        }

        public long getTimestampMillis() {
            return timestampMillis;
        }

        public String getExifModel() {
            return exifModel;
        }

        public int getFocalLength35mm() {
            return focalLength35mm;
        }
    }
}
