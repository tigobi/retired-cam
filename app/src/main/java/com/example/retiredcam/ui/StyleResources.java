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
            case CCD_2005:
                return R.string.style_ccd_2005;
            case WARM_FILM:
                return R.string.style_warm_film;
            case COLD_NIGHT:
                return R.string.style_cold_night;
            case HARD_BW:
                return R.string.style_hard_bw;
            case LOMO_CROSS:
                return R.string.style_lomo_cross;
            case DOUBLE_EXPOSURE:
            default:
                return R.string.style_double_exposure;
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
        if (MediaStoreSaver.CONTACT_SHEET_STYLE_TAG.equals(cleaned)) {
            return context.getString(R.string.style_contact_sheet);
        }
        try {
            return label(context, FilmStyle.valueOf(cleaned));
        } catch (IllegalArgumentException ignored) {
            return context.getString(R.string.style_unknown);
        }
    }
}
