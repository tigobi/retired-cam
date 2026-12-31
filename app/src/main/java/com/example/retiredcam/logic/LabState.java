package com.example.retiredcam.logic;

import java.util.Objects;

/**
 * State for one Photo Lab session: selected film style, framing, resolution, stamp toggle and
 * optional second photo for HOLGA 2x blending.
 */
public final class LabState {
    private FilmStyle style = FilmStyle.EXP_98;
    private LabAspectRatio aspectRatio = LabAspectRatio.ORIGINAL;
    private ResolutionPreset resolutionPreset = ResolutionPreset.P1080;
    private boolean stampEnabled = true;
    private String secondPhotoUri;

    public FilmStyle getStyle() {
        return style;
    }

    public void setStyle(FilmStyle style) {
        this.style = Objects.requireNonNull(style, "style");
    }

    public LabAspectRatio getAspectRatio() {
        return aspectRatio;
    }

    public void setAspectRatio(LabAspectRatio aspectRatio) {
        this.aspectRatio = Objects.requireNonNull(aspectRatio, "aspectRatio");
    }

    public ResolutionPreset getResolutionPreset() {
        return resolutionPreset;
    }

    public void setResolutionPreset(ResolutionPreset resolutionPreset) {
        this.resolutionPreset = Objects.requireNonNull(resolutionPreset, "resolutionPreset");
    }

    public ResolutionPreset cycleResolutionPreset() {
        resolutionPreset = resolutionPreset.next();
        return resolutionPreset;
    }

    public boolean isStampEnabled() {
        return stampEnabled;
    }

    public void setStampEnabled(boolean stampEnabled) {
        this.stampEnabled = stampEnabled;
    }

    public static boolean supportsStamp(FilmStyle style) {
        return style == FilmStyle.EXP_98 || style == FilmStyle.CCD_2005;
    }

    public boolean isStampRelevant() {
        return supportsStamp(style);
    }

    public boolean isSecondPhotoRelevant() {
        return style == FilmStyle.HOLGA_2X;
    }

    public String getSecondPhotoUri() {
        return secondPhotoUri;
    }

    public void setSecondPhotoUri(String secondPhotoUri) {
        this.secondPhotoUri = secondPhotoUri == null || secondPhotoUri.trim().isEmpty()
                ? null : secondPhotoUri;
    }

    public void clearSecondPhotoUri() {
        secondPhotoUri = null;
    }

    public boolean hasSecondPhotoUri() {
        return secondPhotoUri != null && !secondPhotoUri.isEmpty();
    }
}
