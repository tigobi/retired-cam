package com.example.retiredcam.logic;

/**
 * Pure-Java angular helpers for the revolver cylinder.
 * Angles are continuous, unbounded degrees; positive values increase clockwise in the view.
 */
public final class RevolverPhysics {
    public static final int SECTOR_COUNT = 6;
    public static final float DEGREES_PER_SECTOR = 60f;
    public static final float FULL_TURN_DEGREES = 360f;

    private RevolverPhysics() {
    }

    /**
     * Normalizes an angle into [0, 360).
     */
    public static float normalizeAngle(float angleDeg) {
        float normalized = angleDeg % FULL_TURN_DEGREES;
        if (normalized < 0f) {
            normalized += FULL_TURN_DEGREES;
        }
        // Avoid returning 360 for tiny negative values after float rounding.
        if (normalized >= FULL_TURN_DEGREES) {
            normalized = 0f;
        }
        return normalized == 0f ? 0f : normalized; // also turns -0.0f into +0.0f
    }

    /**
     * Maps any continuous angle to a physical chamber index in [0, 5].
     */
    public static int sectorIndex(float angleDeg) {
        double sector = Math.floor((double) angleDeg / DEGREES_PER_SECTOR);
        return (int) Math.floorMod((long) sector, (long) SECTOR_COUNT);
    }

    /**
     * Returns the signed number of 60-degree boundaries crossed while moving from one angle to another.
     * Moving forward gives a positive count; moving backward gives a negative count.
     */
    public static int countTickCrossings(float fromDeg, float toDeg) {
        double from = fromDeg;
        double to = toDeg;
        if (to > from) {
            long start = (long) Math.floor(from / DEGREES_PER_SECTOR);
            long end = (long) Math.floor(to / DEGREES_PER_SECTOR);
            return (int) (end - start);
        }
        if (to < from) {
            long start = (long) Math.ceil(from / DEGREES_PER_SECTOR);
            long end = (long) Math.ceil(to / DEGREES_PER_SECTOR);
            return (int) (end - start);
        }
        return 0;
    }

    /**
     * Nearest multiple of 60 degrees. Exact halfway values round toward positive infinity.
     */
    public static float snapTarget(float angleDeg) {
        return Math.round(angleDeg / DEGREES_PER_SECTOR) * DEGREES_PER_SECTOR;
    }

    /**
     * Frame-rate independent exponential friction. Non-positive time steps leave velocity unchanged.
     */
    public static float velocityAfterDecay(float velocityDegPerSec, float dtSeconds, float frictionPerSecond) {
        if (dtSeconds <= 0f || velocityDegPerSec == 0f) {
            return velocityDegPerSec;
        }
        if (frictionPerSecond < 0f) {
            throw new IllegalArgumentException("frictionPerSecond must be >= 0");
        }
        return (float) (velocityDegPerSec * Math.exp(-frictionPerSecond * (double) dtSeconds));
    }
}
