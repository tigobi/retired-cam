package com.example.retiredcam.logic;

import java.util.Locale;

/**
 * The six chambers of the Retired Camera revolver. Dial codes stay compact for the cartridges;
 * HUD names, flash tints, date stamps and bloom profiles drive each camera look. Aspect ratio and
 * focal length are controlled independently of the selected style.
 */
public enum FilmStyle {
    EXP_98("EXP98", "EXP '98",
            DateStampStyle.QUARTZ, 0xFFFFE0EE, false, HighlightBloomStyle.EXPIRED_MAGENTA,
            "RetiredCam EXP '98"),
    HELIOS_44("H44", "HELIOS 44",
            DateStampStyle.NONE, 0xFFFFE8C2, false, HighlightBloomStyle.HELIOS_GOLDEN,
            "RetiredCam Helios 44"),
    POLAROID_SX70("SX70", "SX-70",
            DateStampStyle.NONE, 0xFFFFF5DD, false, HighlightBloomStyle.INSTANT_GLOW,
            "RetiredCam SX-70"),
    CINE_800T("800T", "CINE 800T",
            DateStampStyle.NONE, 0xFFE8F6FF, false, HighlightBloomStyle.RED_HALATION,
            "RetiredCam Cine 800T"),
    CCD_2005("'05", "CCD 2005",
            DateStampStyle.DIGITAL, 0xFFEBF3FF, false, HighlightBloomStyle.CCD_SPECULAR,
            "RetiredCam CCD 2005"),
    HOLGA_2X("H\u00B72\u00D7", "HOLGA 2\u00D7",
            DateStampStyle.NONE, 0xFFFFEAD0, true, HighlightBloomStyle.NONE,
            "RetiredCam Holga 2x");

    public enum DateStampStyle {
        NONE,
        QUARTZ,
        DIGITAL
    }

    private final String dialLabel;
    private final String hudName;
    private final DateStampStyle dateStampStyle;
    private final int screenFlashTint;
    private final boolean doubleExposure;
    private final HighlightBloomStyle highlightBloomStyle;
    private final String exifCameraModel;

    FilmStyle(String dialLabel, String hudName,
              DateStampStyle dateStampStyle, int screenFlashTint, boolean doubleExposure,
              HighlightBloomStyle highlightBloomStyle, String exifCameraModel) {
        this.dialLabel = dialLabel;
        this.hudName = hudName;
        this.dateStampStyle = dateStampStyle;
        this.screenFlashTint = screenFlashTint;
        this.doubleExposure = doubleExposure;
        this.highlightBloomStyle = highlightBloomStyle;
        this.exifCameraModel = exifCameraModel;
    }

    /**
     * Short uppercase label drawn inside a cylinder chamber.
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

    public HighlightBloomStyle getHighlightBloomStyle() {
        return highlightBloomStyle;
    }

    public String getExifCameraModel() {
        return exifCameraModel;
    }

    /**
     * Safely resolves current and legacy stored style names without throwing from {@code valueOf}.
     * Legacy persisted GR_IIIX / HARD_BW entries migrate to EXP_98; unknown tags return null.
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
            case "GR_IIIX":
            case "HARD_BW":
                return EXP_98;
            case "CONTAX_T2":
            case "WARM_FILM":
                return HELIOS_44;
            case "COLD_NIGHT":
                return CINE_800T;
            case "LOMO_CROSS":
            case "DOUBLE_EXPOSURE":
                return HOLGA_2X;
            case "MJU_II":
                return POLAROID_SX70;
            default:
                return null;
        }
    }

    public static FilmStyle fromStoredNameOrFallback(String rawName, FilmStyle fallback) {
        FilmStyle mapped = fromStoredName(rawName);
        return mapped != null ? mapped : fallback;
    }
}
