package com.example.retiredcam.logic;

/**
 * Photo Lab output framing choices. ORIGINAL preserves the imported photo's aspect ratio;
 * the remaining choices crop to the same camera ratios used by the viewfinder.
 */
public enum LabAspectRatio {
    ORIGINAL("ORIG", "ОРИГ", null),
    RATIO_4_3("4:3", "4:3", CameraAspectRatio.RATIO_4_3),
    RATIO_3_2("3:2", "3:2", CameraAspectRatio.RATIO_3_2),
    RATIO_1_1("1:1", "1:1", CameraAspectRatio.RATIO_1_1);

    private final String labelEn;
    private final String labelRu;
    private final CameraAspectRatio cameraAspectRatio;

    LabAspectRatio(String labelEn, String labelRu, CameraAspectRatio cameraAspectRatio) {
        this.labelEn = labelEn;
        this.labelRu = labelRu;
        this.cameraAspectRatio = cameraAspectRatio;
    }

    public String getLabel(boolean russian) {
        return russian ? labelRu : labelEn;
    }

    public CameraAspectRatio getCameraAspectRatio() {
        return cameraAspectRatio;
    }
}
