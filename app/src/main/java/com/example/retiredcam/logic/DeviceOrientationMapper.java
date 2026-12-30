package com.example.retiredcam.logic;

/**
 * Pure-Java hysteresis mapper from raw {@code OrientationEventListener} degrees to the three
 * supported device orientations: portrait (0), landscape clockwise (90) and landscape
 * counter-clockwise (270).
 *
 * <p>Leaving portrait toward landscape requires crossing 65 degrees away from upright. Returning
 * to portrait only happens within 25 degrees of upright. The upside-down 180-degree sector is
 * ignored so the UI never flips accidentally.</p>
 */
public final class DeviceOrientationMapper {
    public static final int ORIENTATION_UNKNOWN = -1;
    public static final int PORTRAIT = 0;
    public static final int LANDSCAPE_RIGHT = 90;
    public static final int LANDSCAPE_LEFT = 270;

    /** Android {@code Surface.ROTATION_*} numeric values (kept pure-Java for unit tests). */
    public static final int SURFACE_ROTATION_0 = 0;
    public static final int SURFACE_ROTATION_90 = 1;
    public static final int SURFACE_ROTATION_270 = 3;

    private static final int ENTER_LANDSCAPE_THRESHOLD_DEG = 65;
    private static final int RETURN_PORTRAIT_THRESHOLD_DEG = 25;
    private static final int UPSIDE_DOWN_START_DEG = 155;
    private static final int UPSIDE_DOWN_END_DEG = 205;

    private int snappedAngle = PORTRAIT;

    public int getSnappedAngle() {
        return snappedAngle;
    }

    public void reset() {
        snappedAngle = PORTRAIT;
    }

    /**
     * Feeds one raw sensor orientation and returns the snapped angle after hysteresis.
     */
    public int onOrientationChanged(int rawOrientation) {
        if (rawOrientation == ORIENTATION_UNKNOWN) {
            return snappedAngle;
        }
        int angle = ((rawOrientation % 360) + 360) % 360;

        // Ignore the upside-down sector entirely: holding the device through 180 degrees must
        // never trigger a sudden flip.
        if (angle >= UPSIDE_DOWN_START_DEG && angle <= UPSIDE_DOWN_END_DEG) {
            return snappedAngle;
        }

        // Returning (or staying) upright only inside +/-25 degrees of vertical.
        if (angle <= RETURN_PORTRAIT_THRESHOLD_DEG || angle >= 360 - RETURN_PORTRAIT_THRESHOLD_DEG) {
            snappedAngle = PORTRAIT;
            return snappedAngle;
        }

        boolean inRightLandscapeSector = angle >= ENTER_LANDSCAPE_THRESHOLD_DEG
                && angle < UPSIDE_DOWN_START_DEG;
        boolean inLeftLandscapeSector = angle > UPSIDE_DOWN_END_DEG
                && angle <= 360 - ENTER_LANDSCAPE_THRESHOLD_DEG;

        if (snappedAngle == PORTRAIT) {
            if (inRightLandscapeSector) {
                snappedAngle = LANDSCAPE_RIGHT;
            } else if (inLeftLandscapeSector) {
                snappedAngle = LANDSCAPE_LEFT;
            }
        } else if (snappedAngle == LANDSCAPE_RIGHT) {
            if (inLeftLandscapeSector) {
                snappedAngle = LANDSCAPE_LEFT;
            }
        } else if (snappedAngle == LANDSCAPE_LEFT) {
            if (inRightLandscapeSector) {
                snappedAngle = LANDSCAPE_RIGHT;
            }
        }
        return snappedAngle;
    }

    /**
     * Maps a snapped sensor angle to the matching {@code Surface.ROTATION_*} value for CameraX.
     * Top-left landscape (270 degrees) maps to ROTATION_90; top-right (90) maps to ROTATION_270.
     */
    public static int surfaceRotationForSnappedAngle(int snappedAngle) {
        switch (snappedAngle) {
            case LANDSCAPE_LEFT:
                return SURFACE_ROTATION_90;
            case LANDSCAPE_RIGHT:
                return SURFACE_ROTATION_270;
            case PORTRAIT:
            default:
                return SURFACE_ROTATION_0;
        }
    }

    /**
     * UI and drum counter-rotation in degrees (positive is clockwise): +90 for top-left landscape,
     * -90 for top-right landscape, 0 for portrait.
     */
    public static float uiRotationForSnappedAngle(int snappedAngle) {
        switch (snappedAngle) {
            case LANDSCAPE_LEFT:
                return 90f;
            case LANDSCAPE_RIGHT:
                return -90f;
            case PORTRAIT:
            default:
                return 0f;
        }
    }
}
