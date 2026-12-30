package com.example.retiredcam.logic;

/**
 * Editorial collage palettes. DARK is the matte darkroom default; PAPER is the warm print variant.
 */
public enum CollageTheme {
    DARK(0xFF0E0E0E, 0xFF151518, 0xFF2A2A30, 0xFFECE6D8, 0xFF8A8A92, 0xFF242429),
    PAPER(0xFFF2EFE9, 0xFFE9E5DD, 0xFFCFCAC0, 0xFF18181B, 0xFF6E6A63, 0xFFDCD7CE);

    public static final String PREFS_NAME = "retired_collage_state";
    public static final String PREF_KEY = "collage_theme";

    private final int canvasBackground;
    private final int cellBackdrop;
    private final int imageBorder;
    private final int primaryCaption;
    private final int secondaryCaption;
    private final int footerDivider;

    CollageTheme(int canvasBackground, int cellBackdrop, int imageBorder,
                 int primaryCaption, int secondaryCaption, int footerDivider) {
        this.canvasBackground = canvasBackground;
        this.cellBackdrop = cellBackdrop;
        this.imageBorder = imageBorder;
        this.primaryCaption = primaryCaption;
        this.secondaryCaption = secondaryCaption;
        this.footerDivider = footerDivider;
    }

    public int getCanvasBackground() {
        return canvasBackground;
    }

    public int getCellBackdrop() {
        return cellBackdrop;
    }

    public int getImageBorder() {
        return imageBorder;
    }

    public int getPrimaryCaption() {
        return primaryCaption;
    }

    public int getSecondaryCaption() {
        return secondaryCaption;
    }

    public int getFooterDivider() {
        return footerDivider;
    }

    public static CollageTheme fromStoredName(String rawName) {
        if (rawName != null) {
            for (CollageTheme theme : values()) {
                if (theme.name().equalsIgnoreCase(rawName.trim())) {
                    return theme;
                }
            }
        }
        return DARK;
    }
}
