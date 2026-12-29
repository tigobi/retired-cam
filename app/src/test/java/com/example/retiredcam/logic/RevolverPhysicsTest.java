package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

public class RevolverPhysicsTest {

    private static final float EPS = 0.0001f;

    @Test
    public void normalizeHandlesNegativeAndWrappedAngles() {
        assertEquals(0f, RevolverPhysics.normalizeAngle(0f), EPS);
        assertEquals(10f, RevolverPhysics.normalizeAngle(370f), EPS);
        assertEquals(350f, RevolverPhysics.normalizeAngle(-10f), EPS);
        assertEquals(0f, RevolverPhysics.normalizeAngle(-360f), EPS);
        assertEquals(0f, RevolverPhysics.normalizeAngle(720f), EPS);
        assertEquals(1f, RevolverPhysics.normalizeAngle(-719f), EPS);
        assertEquals(0f, RevolverPhysics.normalizeAngle(-0.0f), EPS);
        float normalized = RevolverPhysics.normalizeAngle(-0.000001f);
        assertEquals(0f, normalized, EPS);
        assertEquals(Float.floatToIntBits(0f), Float.floatToIntBits(normalized));
    }

    @Test
    public void sectorIndexUsesContinuousChambersAndWrapsNegatives() {
        assertEquals(0, RevolverPhysics.sectorIndex(0f));
        assertEquals(0, RevolverPhysics.sectorIndex(59.999f));
        assertEquals(1, RevolverPhysics.sectorIndex(60f));
        assertEquals(5, RevolverPhysics.sectorIndex(359.999f));
        assertEquals(0, RevolverPhysics.sectorIndex(360f));
        assertEquals(0, RevolverPhysics.sectorIndex(-360f));
        assertEquals(5, RevolverPhysics.sectorIndex(-0.001f));
        assertEquals(5, RevolverPhysics.sectorIndex(-60f));
        assertEquals(4, RevolverPhysics.sectorIndex(-60.001f));
        assertEquals(1, RevolverPhysics.sectorIndex(780f));
    }

    @Test
    public void tickCrossingsAreSignedAndCountAllBoundaries() {
        assertEquals(0, RevolverPhysics.countTickCrossings(10f, 10f));
        assertEquals(1, RevolverPhysics.countTickCrossings(0f, 60f));
        assertEquals(2, RevolverPhysics.countTickCrossings(0f, 120f));
        assertEquals(0, RevolverPhysics.countTickCrossings(0f, 59.9f));
        assertEquals(1, RevolverPhysics.countTickCrossings(-1f, 0f));
        assertEquals(1, RevolverPhysics.countTickCrossings(-30f, 30f));
        assertEquals(-1, RevolverPhysics.countTickCrossings(30f, -30f));
        assertEquals(-1, RevolverPhysics.countTickCrossings(0f, -60f));
        assertEquals(6, RevolverPhysics.countTickCrossings(0f, 360f));
        assertEquals(-6, RevolverPhysics.countTickCrossings(0f, -360f));
        assertEquals(6, RevolverPhysics.countTickCrossings(-180f, 180f));
        assertEquals(-3, RevolverPhysics.countTickCrossings(100f, -100f));
        assertEquals(3, RevolverPhysics.countTickCrossings(-100f, 100f));
        assertEquals(1, RevolverPhysics.countTickCrossings(60f, 120f));
        assertEquals(-1, RevolverPhysics.countTickCrossings(120f, 60f));
        assertEquals(0, RevolverPhysics.countTickCrossings(60f, 60.1f));
        assertEquals(0, RevolverPhysics.countTickCrossings(60f, 59.9f));
    }

    @Test
    public void snapTargetChoosesNearestSixtyDegreeMultiple() {
        assertEquals(0f, RevolverPhysics.snapTarget(0f), EPS);
        assertEquals(0f, RevolverPhysics.snapTarget(29.9f), EPS);
        assertEquals(60f, RevolverPhysics.snapTarget(30.1f), EPS);
        assertEquals(-60f, RevolverPhysics.snapTarget(-30.1f), EPS);
        assertEquals(0f, RevolverPhysics.snapTarget(-29.9f), EPS);
        assertEquals(360f, RevolverPhysics.snapTarget(350f), EPS);
        assertEquals(-360f, RevolverPhysics.snapTarget(-350f), EPS);
        assertEquals(120f, RevolverPhysics.snapTarget(95f), EPS);
        assertEquals(-120f, RevolverPhysics.snapTarget(-95f), EPS);
        // Ties round toward positive infinity.
        assertEquals(60f, RevolverPhysics.snapTarget(30f), EPS);
        assertEquals(0f, RevolverPhysics.snapTarget(-30f), EPS);
    }

    @Test
    public void frictionDecayIsFrameRateIndependentAndKeepsSign() {
        assertEquals(120f, RevolverPhysics.velocityAfterDecay(120f, 0f, 3f), EPS);
        float once = RevolverPhysics.velocityAfterDecay(120f, 1f, 2.5f);
        float firstHalf = RevolverPhysics.velocityAfterDecay(120f, 0.5f, 2.5f);
        float secondHalf = RevolverPhysics.velocityAfterDecay(firstHalf, 0.5f, 2.5f);
        assertEquals(once, secondHalf, 0.001f);
        assertEquals(120f * (float) Math.exp(-2.5), once, 0.01f);
        assertEquals(-once, RevolverPhysics.velocityAfterDecay(-120f, 1f, 2.5f), 0.01f);

        float slowDown = RevolverPhysics.velocityAfterDecay(120f, 0.5f, 2.5f);
        assertEquals(true, Math.abs(slowDown) < 120f);
        assertEquals(true, Math.abs(slowDown) > Math.abs(once));

        assertThrows(IllegalArgumentException.class,
                () -> RevolverPhysics.velocityAfterDecay(120f, 1f, -1f));
    }

    @Test
    public void firingChamberTracksTopPositionAndMatchesTopChamberHitAcrossFullTurns() {
        assertEquals(0, RevolverPhysics.firingChamberIndex(0f));
        assertEquals(0, RevolverPhysics.firingChamberIndex(29.9f));
        assertEquals(1, RevolverPhysics.firingChamberIndex(30.1f));
        assertEquals(1, RevolverPhysics.firingChamberIndex(60f));
        assertEquals(0, RevolverPhysics.firingChamberIndex(360f));
        assertEquals(0, RevolverPhysics.firingChamberIndex(-1f));
        assertEquals(5, RevolverPhysics.firingChamberIndex(-60f));
        assertEquals(5, RevolverPhysics.firingChamberIndex(300f));

        float orbit = 100f;
        float chamberRadius = 30f;
        for (int step = -2; step < 3; step++) {
            for (int chamber = 0; chamber < RevolverPhysics.SECTOR_COUNT; chamber++) {
                float angle = chamber * 60f + step * 360f;
                assertEquals(chamber, RevolverPhysics.firingChamberIndex(angle));
                assertEquals(chamber,
                        RevolverPhysics.hitTestChamber(angle, 0f, -orbit, orbit, chamberRadius));
            }
        }
    }

    @Test
    public void uprightLabelCounterRotationCancelsAnyCylinderAngle() {
        assertEquals(0f, RevolverPhysics.uprightLabelRotationDeg(0f), EPS);
        assertEquals(-60f, RevolverPhysics.uprightLabelRotationDeg(60f), EPS);
        assertEquals(-300f, RevolverPhysics.uprightLabelRotationDeg(300f), EPS);
        assertEquals(-330f, RevolverPhysics.uprightLabelRotationDeg(-30f), EPS);
        float[] angles = {-725f, -90f, 0f, 37.5f, 180f, 359.9f, 780f};
        for (float angle : angles) {
            float normalized = RevolverPhysics.normalizeAngle(angle);
            float upright = RevolverPhysics.uprightLabelRotationDeg(normalized);
            assertEquals(0f, RevolverPhysics.normalizeAngle(normalized + upright), 0.001f);
        }
    }

    @Test
    public void chamberDirectionsAndNearestIndexFollowCylinderRotation() {
        assertEquals(0f, RevolverPhysics.chamberDirectionDeg(0f, 0), EPS);
        assertEquals(300f, RevolverPhysics.chamberDirectionDeg(0f, 1), EPS);
        assertEquals(180f, RevolverPhysics.chamberDirectionDeg(0f, 3), EPS);
        assertEquals(0f, RevolverPhysics.chamberDirectionDeg(60f, 1), EPS);
        assertEquals(350f, RevolverPhysics.chamberDirectionDeg(350f, 0), EPS);

        assertEquals(0, RevolverPhysics.nearestChamberIndex(0f, 0f));
        assertEquals(5, RevolverPhysics.nearestChamberIndex(0f, 60f));
        assertEquals(1, RevolverPhysics.nearestChamberIndex(0f, 300f));
        assertEquals(1, RevolverPhysics.nearestChamberIndex(60f, 0f));
        assertEquals(2, RevolverPhysics.nearestChamberIndex(125f, 0f));
        assertThrows(IllegalArgumentException.class, () -> RevolverPhysics.chamberDirectionDeg(0f, -1));
        assertThrows(IllegalArgumentException.class, () -> RevolverPhysics.chamberDirectionDeg(0f, 6));
    }

    @Test
    public void hitTestFindsVisibleChambersAndRejectsGapsOrOutsiders() {
        float orbit = 60f;
        float chamberRadius = 23f;
        // At angle 0, chamber 0 sits at 12 o'clock: dx=0, dy=-orbit.
        // Physical indices run counterclockwise around the dial: 0 top, 5 upper-right, 1 upper-left.
        assertEquals(0, RevolverPhysics.hitTestChamber(0f, 0f, -orbit, orbit, chamberRadius));
        assertEquals(5, RevolverPhysics.hitTestChamber(0f, orbit * 0.8660254f, -orbit * 0.5f,
                orbit, chamberRadius));
        assertEquals(1, RevolverPhysics.hitTestChamber(0f, -orbit * 0.8660254f, -orbit * 0.5f,
                orbit, chamberRadius));
        assertEquals(3, RevolverPhysics.hitTestChamber(0f, 0f, orbit, orbit, chamberRadius));
        // Rotating by +60 brings chamber 1 to the firing position and chamber 0 to upper-right.
        assertEquals(1, RevolverPhysics.hitTestChamber(60f, 0f, -orbit, orbit, chamberRadius));
        assertEquals(0, RevolverPhysics.hitTestChamber(60f, orbit * 0.8660254f, -orbit * 0.5f,
                orbit, chamberRadius));
        // Center hub, rim gap, and outside the silhouette miss.
        assertEquals(-1, RevolverPhysics.hitTestChamber(0f, 0f, 0f, orbit, chamberRadius));
        assertEquals(-1, RevolverPhysics.hitTestChamber(0f, 0f, -orbit * 0.45f, orbit, chamberRadius));
        assertEquals(-1, RevolverPhysics.hitTestChamber(0f, 0f, -orbit * 1.9f, orbit, chamberRadius));
        // Direction halfway between chambers misses both.
        float halfGapX = (float) Math.sin(Math.toRadians(30)) * orbit;
        float halfGapY = (float) -Math.cos(Math.toRadians(30)) * orbit;
        assertEquals(-1, RevolverPhysics.hitTestChamber(0f, halfGapX, halfGapY, orbit, chamberRadius));
        assertEquals(-1, RevolverPhysics.hitTestChamber(0f, 0f, -orbit, 0f, chamberRadius));
    }

    @Test
    public void targetAngleBringsChamberToTopUsingShortestPath() {
        assertEquals(120f, RevolverPhysics.targetAngleForChamber(0f, 2), EPS);
        assertEquals(360f, RevolverPhysics.targetAngleForChamber(350f, 0), EPS);
        assertEquals(-60f, RevolverPhysics.targetAngleForChamber(10f, 5), EPS);
        assertEquals(420f, RevolverPhysics.targetAngleForChamber(420f, 1), EPS);
        assertEquals(360f, RevolverPhysics.targetAngleForChamber(420f, 0), EPS);
        assertEquals(240f, RevolverPhysics.targetAngleForChamber(155f, 4), EPS);
        assertEquals(-60f, RevolverPhysics.targetAngleForChamber(-30f, 5), EPS);
        assertEquals(0f, RevolverPhysics.targetAngleForChamber(-30f, 0), EPS);
        assertThrows(IllegalArgumentException.class,
                () -> RevolverPhysics.targetAngleForChamber(0f, 6));
    }
}
