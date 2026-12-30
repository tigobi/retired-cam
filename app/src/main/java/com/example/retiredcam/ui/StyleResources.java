package com.example.retiredcam.ui;

import android.content.Context;

import androidx.annotation.StringRes;

import com.example.retiredcam.R;
import com.example.retiredcam.camera.MediaStoreSaver;
import com.example.retiredcam.camera.PhotoExif;
import com.example.retiredcam.logic.FilmStyle;

/**
 * Maps pure-logic FilmStyle values and EXIF tags to localized display labels.
 */
public final class StyleResources {
    private StyleResources() {
    }

    @StringRes
    public static int labelRes(FilmStyle style) {
        switch (style) {
            case GR_IIIX:
                return R.string.camera_gr_iiix;
            case CONTAX_T2:
                return R.string.camera_contax_t2;
            case POLAROID_SX70:
                return R.string.camera_sx70;
            case CINE_800T:
                return R.string.camera_cine_800t;
            case CCD_2005:
                return R.string.camera_ccd_2005;
            case HOLGA_2X:
            default:
                return R.string.camera_holga_2x;
        }
    }

    public static String label(Context context, FilmStyle style) {
        return context.getString(labelRes(style));
    }

    public static String labelForTag(Context context, String rawTag) {
        String cleaned = PhotoExif.normalizeStyleTag(rawTag);
        if (cleaned.isEmpty()) {
            return context.getString(R.string.style_unknown);
        }
        if (MediaStoreSaver.COLLAGE_STYLE_TAG.equals(cleaned)
                || MediaStoreSaver.LEGACY_CONTACT_SHEET_STYLE_TAG.equals(cleaned)) {
            return context.getString(R.string.style_collage);
        }
        FilmStyle mapped = FilmStyle.fromStoredName(cleaned);
        if (mapped == null) {
            return context.getString(R.string.style_unknown);
        }
        return label(context, mapped);
    }
}
