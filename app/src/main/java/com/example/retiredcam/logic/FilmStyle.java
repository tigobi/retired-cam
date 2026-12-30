package com.example.retiredcam.logic;

import java.util.Locale;

/**
 * The six chambers of the Retired Camera revolver. Dial codes stay compact for the cartridges;
 * HUD names, native focal lengths, flash tints and date-stamp styles drive the full camera look.
 */
public enum FilmStyle {
    GR_IIIX("GR40", "GR IIIx \u00B7 40MM", 40, DateStampStyle.NONE,
            0xFFF5F5F5, false, "RetiredCam GR-IIIx (40mm)"),
    CONTAX_T2("T2", "CONTAX T2 \u00B7 38MM", 38, DateStampStyle.NONE,
            0xFFFFF0D6, false, "RetiredCam Contax-T2 (38mm)"),
    MJU_II("MJU", "MJU II \u00B7 35MM", 35, DateStampStyle.QUARTZ,
            0xFFF0F6FF, false, "RetiredCam MJU-II (35mm)"),
    CINE_800T("800T", "CINE 800T \u00B7 28MM", 28, DateStampStyle.NONE,
            0xFFE8F6FF, false, "RetiredCam Cine-800T (28mm)"),
    CCD_2005("'05", "CCD 2005 \u00B7 28MM", 28, DateStampStyle.DIGITAL,
            0xFFEBF3FF, false, "RetiredCam CCD-2005 (28mm)"),
    HOLGA_2X("H\u00B72\u00D7", "HOLGA 2\u00D7 \u00B7 50MM", 50, DateStampStyle.NONE,
            0xFFFFEAD0, true, "RetiredCam Holga-2x (50mm)");

    public enum DateStampStyle {
        NONE,
        QUARTZ,
        DIGITAL
    }

    private final String dialLabel;
    private final String hudName;
    private final int nativeFocalLengthMm;
    private final DateStampStyle dateStampStyle;
    private final int screenFlashTint;
    private final boolean doubleExposure;
    private final String exifCameraModel;

    FilmStyle(String dialLabel, String hudName, int nativeFocalLengthMm,
              DateStampStyle dateStampStyle, int screenFlashTint,
              boolean doubleExposure, String exifCameraModel) {
        this.dialLabel = dialLabel;
        this.hudName = hudName;
        this.nativeFocalLengthMm = nativeFocalLengthMm;
        this.dateStampStyle = dateStampStyle;
        this.screenFlashTint = screenFlashTint;
        this.doubleExposure = doubleExposure;
        this.exifCameraModel = exifCameraModel;
    }

    /**
     * Short uppercase label drawn inside a LIVE-mode cylinder chamber.
     */
    public String getDialLabel() {
        return dialLabel;
    }

    /**
     * Full camera name shown in the shoulder readout and gallery labels.
     */
    public String getHudName() {
        return hudName;
    }

    public int getNativeFocalLengthMm() {
        return nativeFocalLengthMm;
    }

    public int getScreenFlashTint() {
        return screenFlashTint;
    }

    public boolean hasDateStamp() {
        return dateStampStyle != DateStampStyle.NONE;
    }

    public DateStampStyle getDateStampStyle() {
        return dateStampStyle;
    }

    public boolean isDoubleExposure() {
        return doubleExposure;
    }

    public String getExifCameraModel() {
        return exifCameraModel;
    }

    /**
     * Safely resolves current and legacy stored style names without throwing from {@code valueOf}.
     * Legacy camera names are migrated to their closest new camera; unknown tags return null.
     */
    public static FilmStyle fromStoredName(String rawName) {
        if (rawName == null) {
            return null;
        }
        String cleaned = rawName.replace("\u0000", "").trim();
        if (cleaned.isEmpty()) {
            return null;
        }
        String key = cleaned.toUpperCase(Locale.ROOT);
        try {
            return FilmStyle.valueOf(key);
        } catch (IllegalArgumentException ignored) {
            // Fall through to legacy persisted enum tags from earlier app versions.
        }
        switch (key) {
            case "WARM_FILM":
                return CONTAX_T2;
            case "COLD_NIGHT":
                return CINE_800T;
            case "HARD_BW":
                return GR_IIIX;
            case "LOMO_CROSS":
            case "DOUBLE_EXPOSURE":
                return HOLGA_2X;
            default:
                return null;
        }
    }

    public static FilmStyle fromStoredNameOrFallback(String rawName, FilmStyle fallback) {
        FilmStyle mapped = fromStoredName(rawName);
        return mapped != null ? mapped : fallback;
    }
}
