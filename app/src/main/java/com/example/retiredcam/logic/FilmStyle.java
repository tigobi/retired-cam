package com.example.retiredcam.logic;

/**
 * The six chambers of the Retired Camera revolver.
 */
public enum FilmStyle {
    CCD_2005("CCD 2005", "'05"),
    WARM_FILM("WARM GOLD", "AU"),
    COLD_NIGHT("CINE NIGHT", "CN"),
    HARD_BW("HARD B&W", "BW"),
    LOMO_CROSS("LOMO CROSS", "LM"),
    DOUBLE_EXPOSURE("DEFECT: DOUBLE EXP", "2\u00D7");

    private final String displayLabel;
    private final String headstampCode;

    FilmStyle(String displayLabel, String headstampCode) {
        this.displayLabel = displayLabel;
        this.headstampCode = headstampCode;
    }

    public String getDisplayLabel() {
        return displayLabel;
    }

    /**
     * Tiny brass-rim headstamp shown only in PEEK mode.
     */
    public String getHeadstampCode() {
        return headstampCode;
    }
}
