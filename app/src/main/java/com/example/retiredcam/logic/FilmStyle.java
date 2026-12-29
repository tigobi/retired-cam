package com.example.retiredcam.logic;

/**
 * The six chambers of the Retired Camera revolver.
 */
public enum FilmStyle {
    CCD_2005("CCD 2005", "'05"),
    WARM_FILM("WARM GOLD", "GOLD"),
    COLD_NIGHT("CINE NIGHT", "CINE"),
    HARD_BW("HARD B&W", "B&W"),
    LOMO_CROSS("LOMO CROSS", "LOMO"),
    DOUBLE_EXPOSURE("DEFECT: DOUBLE EXP", "2\u00D7");

    private final String displayLabel;
    private final String dialLabel;

    FilmStyle(String displayLabel, String dialLabel) {
        this.displayLabel = displayLabel;
        this.dialLabel = dialLabel;
    }

    public String getDisplayLabel() {
        return displayLabel;
    }

    /**
     * Short uppercase label engraved inside a LIVE-mode cylinder chamber.
     */
    public String getDialLabel() {
        return dialLabel;
    }
}
