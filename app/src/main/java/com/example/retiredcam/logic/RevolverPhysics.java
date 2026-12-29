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

    /**
     * Physical chamber nearest the fixed 12 o'clock firing position for the current angle.
     */
    public static int firingChamberIndex(float cylinderAngleDeg) {
        long sector = Math.round(cylinderAngleDeg / (double) DEGREES_PER_SECTOR);
        return (int) Math.floorMod(sector, (long) SECTOR_COUNT);
    }

    /**
     * Counter-rotation needed inside a rotating cylinder so text drawn at a chamber stays upright.
     */
    public static float uprightLabelRotationDeg(float cylinderAngleDeg) {
        return -normalizeAngle(cylinderAngleDeg);
    }

    /**
     * Direction of a physical chamber in view space, measured clockwise from 12 o'clock.
     */
    public static float chamberDirectionDeg(float cylinderAngleDeg, int chamberIndex) {
        checkChamberIndex(chamberIndex);
        return normalizeAngle(cylinderAngleDeg - chamberIndex * DEGREES_PER_SECTOR);
    }

    /**
     * Nearest physical chamber to a direction measured clockwise from 12 o'clock.
     */
    public static int nearestChamberIndex(float cylinderAngleDeg, float bearingFromTopClockwiseDeg) {
        double sectors = (cylinderAngleDeg - bearingFromTopClockwiseDeg) / (double) DEGREES_PER_SECTOR;
        return (int) Math.floorMod(Math.round(sectors), (long) SECTOR_COUNT);
    }

    /**
     * Hit-tests a viewfinder touch (dx right, dy down from the cylinder center) against the six
     * visible cartridge chambers. Returns 0..5 or -1 when the touch misses every chamber.
     */
    public static int hitTestChamber(float cylinderAngleDeg, float dx, float dy,
                                     float orbitRadius, float chamberRadius) {
        if (orbitRadius <= 0f || chamberRadius <= 0f) {
            return -1;
        }
        double hitRadius = chamberRadius * 1.22;
        double hitRadiusSquared = hitRadius * hitRadius;
        for (int index = 0; index < SECTOR_COUNT; index++) {
            double angle = Math.toRadians(chamberDirectionDeg(cylinderAngleDeg, index));
            double centerX = Math.sin(angle) * orbitRadius;
            double centerY = -Math.cos(angle) * orbitRadius;
            double ox = dx - centerX;
            double oy = dy - centerY;
            if (ox * ox + oy * oy <= hitRadiusSquared) {
                return index;
            }
        }
        return -1;
    }

    /**
     * Nearest equivalent target angle that brings the requested physical chamber to 12 o'clock.
     * The returned angle stays close to the current continuous angle so the view takes the
     * shortest mechanical path instead of unwinding accumulated turns.
     */
    public static float targetAngleForChamber(float currentAngleDeg, int chamberIndex) {
        checkChamberIndex(chamberIndex);
        float desired = normalizeAngle(chamberIndex * DEGREES_PER_SECTOR);
        float currentNormalized = normalizeAngle(currentAngleDeg);
        float delta = desired - currentNormalized;
        delta %= FULL_TURN_DEGREES;
        if (delta > 180f) {
            delta -= FULL_TURN_DEGREES;
        } else if (delta < -180f) {
            delta += FULL_TURN_DEGREES;
        }
        return currentAngleDeg + delta;
    }

    private static void checkChamberIndex(int chamberIndex) {
        if (chamberIndex < 0 || chamberIndex >= SECTOR_COUNT) {
            throw new IllegalArgumentException("Chamber index must be in [0, 5]: " + chamberIndex);
        }
    }
}
