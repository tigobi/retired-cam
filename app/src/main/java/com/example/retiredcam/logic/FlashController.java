package com.example.retiredcam.logic;

/**
 * Pure-Java flash state for rear hardware flash, front screen flash, and screen-brightness
 * transitions used by the front framing fill and capture pulse.
 */
public final class FlashController {
    /** Mirrors CameraX {@code ImageCapture.FLASH_MODE_OFF}. */
    public static final int MODE_OFF = 0;
    /** Mirrors CameraX {@code ImageCapture.FLASH_MODE_ON}. */
    public static final int MODE_ON = 1;
    /** Mirrors CameraX {@code ImageCapture.FLASH_MODE_SCREEN}. */
    public static final int MODE_SCREEN = 3;

    /** Mirrors {@code WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE}. */
    public static final float BRIGHTNESS_NONE = -1f;
    public static final float BRIGHTNESS_FRAMING = 0.75f;
    public static final float BRIGHTNESS_PULSE = 1.0f;

    private boolean rearHardwareFlashOn;
    private boolean frontScreenFlashEnabled;
    private float savedWindowBrightness = BRIGHTNESS_NONE;
    private boolean windowBrightnessCaptured;

    public boolean isFlashSupported(boolean frontCamera, boolean hasHardwareFlash) {
        return frontCamera || hasHardwareFlash;
    }

    public boolean isFlashEnabled(boolean frontCamera, boolean hasHardwareFlash) {
        if (frontCamera) {
            return frontScreenFlashEnabled;
        }
        return hasHardwareFlash && rearHardwareFlashOn;
    }

    public boolean isFrontScreenFlashEnabled() {
        return frontScreenFlashEnabled;
    }

    public boolean isRearHardwareFlashOn() {
        return rearHardwareFlashOn;
    }

    /**
     * Toggles the active lens's flash state. Rear hardware flash toggles OFF/ON; front flash
     * toggles its independent screen-flash flag and never depends on a hardware flash unit.
     */
    public boolean cycleFlash(boolean frontCamera, boolean hasHardwareFlash) {
        if (frontCamera) {
            frontScreenFlashEnabled = !frontScreenFlashEnabled;
        } else if (hasHardwareFlash) {
            rearHardwareFlashOn = !rearHardwareFlashOn;
        }
        return isFlashEnabled(frontCamera, hasHardwareFlash);
    }

    public int resolveFlashMode(boolean frontCamera, boolean hasHardwareFlash) {
        if (frontCamera) {
            return frontScreenFlashEnabled ? MODE_SCREEN : MODE_OFF;
        }
        return hasHardwareFlash && rearHardwareFlashOn ? MODE_ON : MODE_OFF;
    }

    public float startFramingBrightness(float currentWindowBrightness) {
        captureCurrentBrightness(currentWindowBrightness);
        return BRIGHTNESS_FRAMING;
    }

    public float startPulseBrightness(float currentWindowBrightness) {
        captureCurrentBrightness(currentWindowBrightness);
        return BRIGHTNESS_PULSE;
    }

    public float clearPulseBrightness(boolean frontScreenFlashAiming) {
        if (frontScreenFlashAiming) {
            return BRIGHTNESS_FRAMING;
        }
        return restoreBrightness();
    }

    public float restoreBrightness() {
        float restored = windowBrightnessCaptured ? savedWindowBrightness : BRIGHTNESS_NONE;
        windowBrightnessCaptured = false;
        savedWindowBrightness = BRIGHTNESS_NONE;
        return restored;
    }

    public boolean hasSavedWindowBrightness() {
        return windowBrightnessCaptured;
    }

    private void captureCurrentBrightness(float currentWindowBrightness) {
        if (!windowBrightnessCaptured) {
            savedWindowBrightness = currentWindowBrightness;
            windowBrightnessCaptured = true;
        }
    }
}
