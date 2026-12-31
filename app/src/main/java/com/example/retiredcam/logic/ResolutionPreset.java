package com.example.retiredcam.logic;

/**
 * Selectable 4:3 output resolutions. All capture frames stay 4:3 / 3:4; only pixel dimensions vary.
 */
public enum ResolutionPreset {
    P480("480P", 640, 480, 480, 640),
    P720("720P", 960, 720, 720, 960),
    P1080("1080P", 1440, 1080, 1080, 1440);

    public static final String PREFS_NAME = "retired_camera_state";
    public static final String PREF_KEY = "resolution_preset";

    private final String label;
    private final int landscapeWidth;
    private final int landscapeHeight;
    private final int portraitWidth;
    private final int portraitHeight;

    ResolutionPreset(String label, int landscapeWidth, int landscapeHeight,
                     int portraitWidth, int portraitHeight) {
        this.label = label;
        this.landscapeWidth = landscapeWidth;
        this.landscapeHeight = landscapeHeight;
        this.portraitWidth = portraitWidth;
        this.portraitHeight = portraitHeight;
    }

    public String getLabel() {
        return label;
    }

    public int getLandscapeWidth() {
        return landscapeWidth;
    }

    public int getLandscapeHeight() {
        return landscapeHeight;
    }

    public int getPortraitWidth() {
        return portraitWidth;
    }

    public int getPortraitHeight() {
        return portraitHeight;
    }

    public ResolutionPreset next() {
        ResolutionPreset[] values = values();
        return values[(ordinal() + 1) % values.length];
    }

    public static ResolutionPreset fromStoredName(String name) {
        if (name != null) {
            for (ResolutionPreset preset : values()) {
                if (preset.name().equals(name)) {
                    return preset;
                }
            }
        }
        return P720;
    }
}
