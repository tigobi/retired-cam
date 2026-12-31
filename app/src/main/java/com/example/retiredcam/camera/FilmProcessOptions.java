package com.example.retiredcam.camera;

import android.graphics.Bitmap;

import com.example.retiredcam.logic.CameraAspectRatio;
import com.example.retiredcam.logic.FilmStyle;
import com.example.retiredcam.logic.LabAspectRatio;
import com.example.retiredcam.logic.ResolutionPreset;

/**
 * Shared options for camera and Photo Lab renders. Lab uses LabAspectRatio while the camera uses
 * CameraAspectRatio; HOLGA_2X optionally blends a second imported bitmap.
 */
public final class FilmProcessOptions {
    private final FilmStyle style;
    private final LabAspectRatio labAspectRatio;
    private final CameraAspectRatio cameraAspectRatio;
    private final ResolutionPreset resolutionPreset;
    private final boolean stampEnabled;
    private final long stampTimestampMs;
    private final Bitmap secondBitmap;
    private final int secondRotationDegrees;
    private final boolean secondMirrorHorizontally;

    public FilmProcessOptions(FilmStyle style, LabAspectRatio labAspectRatio,
                              CameraAspectRatio cameraAspectRatio,
                              ResolutionPreset resolutionPreset, boolean stampEnabled,
                              long stampTimestampMs, Bitmap secondBitmap,
                              int secondRotationDegrees, boolean secondMirrorHorizontally) {
        this.style = style;
        this.labAspectRatio = labAspectRatio;
        this.cameraAspectRatio = cameraAspectRatio;
        this.resolutionPreset = resolutionPreset;
        this.stampEnabled = stampEnabled;
        this.stampTimestampMs = stampTimestampMs;
        this.secondBitmap = secondBitmap;
        this.secondRotationDegrees = secondRotationDegrees;
        this.secondMirrorHorizontally = secondMirrorHorizontally;
    }

    public FilmStyle getStyle() {
        return style;
    }

    public LabAspectRatio getLabAspectRatio() {
        return labAspectRatio;
    }

    public CameraAspectRatio getCameraAspectRatio() {
        return cameraAspectRatio;
    }

    public ResolutionPreset getResolutionPreset() {
        return resolutionPreset;
    }

    public boolean isStampEnabled() {
        return stampEnabled;
    }

    public long getStampTimestampMs() {
        return stampTimestampMs;
    }

    public Bitmap getSecondBitmap() {
        return secondBitmap;
    }

    public int getSecondRotationDegrees() {
        return secondRotationDegrees;
    }

    public boolean isSecondMirrorHorizontally() {
        return secondMirrorHorizontally;
    }
}
