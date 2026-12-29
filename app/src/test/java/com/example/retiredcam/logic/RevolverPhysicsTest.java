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
}
