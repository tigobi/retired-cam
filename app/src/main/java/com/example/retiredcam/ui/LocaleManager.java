package com.example.retiredcam.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import com.example.retiredcam.logic.ResolutionPreset;

import java.util.Locale;

/**
 * Persists the EN/RU choice and applies it through AppCompatDelegate at every activity startup.
 * When no manual choice exists, the device locale is respected.
 */
public final class LocaleManager {
    public static final String LANG_EN = "en";
    public static final String LANG_RU = "ru";
    public static final String KEY_LANGUAGE = "app_language";

    private LocaleManager() {
    }

    public static void applySavedLocale(Context context) {
        String saved = getSavedLanguage(context);
        if (LANG_EN.equals(saved) || LANG_RU.equals(saved)) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(saved));
        }
    }

    public static String getSavedLanguage(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(
                ResolutionPreset.PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getString(KEY_LANGUAGE, null);
    }

    public static String currentLanguage(Context context) {
        String saved = getSavedLanguage(context);
        if (LANG_EN.equals(saved) || LANG_RU.equals(saved)) {
            return saved;
        }
        Configuration configuration = context.getResources().getConfiguration();
        Locale locale = configuration.getLocales().isEmpty()
                ? Locale.getDefault()
                : configuration.getLocales().get(0);
        return "ru".equals(locale.getLanguage()) ? LANG_RU : LANG_EN;
    }

    public static void setLanguage(Context context, String languageTag) {
        String normalized = LANG_RU.equals(languageTag) ? LANG_RU : LANG_EN;
        context.getSharedPreferences(ResolutionPreset.PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LANGUAGE, normalized)
                .apply();
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(normalized));
    }
}
