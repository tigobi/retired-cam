package com.example.retiredcam.logic;

/**
 * The six chambers of the Retired Camera revolver. Localized display names live in Android string
 * resources; the short dial labels stay compact and universal so they fit inside cartridge rims.
 */
public enum FilmStyle {
    CCD_2005("'05"),
    WARM_FILM("GOLD"),
    COLD_NIGHT("CINE"),
    HARD_BW("B&W"),
    LOMO_CROSS("LOMO"),
    DOUBLE_EXPOSURE("2\u00D7");

    private final String dialLabel;

    FilmStyle(String dialLabel) {
        this.dialLabel = dialLabel;
    }

    /**
     * Short uppercase label drawn inside a LIVE-mode cylinder chamber.
     */
    public String getDialLabel() {
        return dialLabel;
    }
}
