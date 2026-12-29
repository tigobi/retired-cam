package com.example.retiredcam.logic;

/**
 * The six chambers of the Retired Camera revolver.
 */
public enum FilmStyle {
    CCD_2005("CCD 2005"),
    WARM_FILM("WARM GOLD"),
    COLD_NIGHT("CINE NIGHT"),
    HARD_BW("HARD B&W"),
    LOMO_CROSS("LOMO CROSS"),
    DOUBLE_EXPOSURE("DEFECT: DOUBLE EXP");

    private final String displayLabel;

    FilmStyle(String displayLabel) {
        this.displayLabel = displayLabel;
    }

    public String getDisplayLabel() {
        return displayLabel;
    }
}
