package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RevolverGeometryTest {
    private static final float EPS = 0.0001f;

    @Test
    public void keepsSixChambersAndSubtleFivePercentScallops() {
        assertEquals(6, RevolverGeometry.CHAMBER_COUNT);
        assertEquals(0.05f, RevolverGeometry.FLUTE_DEPTH_RATIO, EPS);
        assertEquals(95f, RevolverGeometry.fluteValleyRadius(100f), EPS);
        assertEquals(5f, RevolverGeometry.fluteDepth(100f), EPS);
        assertEquals(14f, RevolverGeometry.fluteHalfAngleDegrees(), 0.01f);
        assertTrue(RevolverGeometry.fluteHalfAngleDegrees() < 15f);
    }

    @Test
    public void liveAndBlindPrimersUseDistinctAuthenticProportions() {
        float chamberRadius = 41.4f;
        float live = RevolverGeometry.primerRadius(chamberRadius, true);
        float blind = RevolverGeometry.primerRadius(chamberRadius, false);
        assertEquals(chamberRadius * 0.48f, live, EPS);
        assertEquals(chamberRadius * 0.33f, blind, EPS);
        assertTrue("BLIND primer must be visibly smaller than LIVE", blind < live);
        assertEquals(RevolverGeometry.PRIMER_LIVE_RADIUS_RATIO, 0.48f, EPS);
        assertEquals(RevolverGeometry.PRIMER_BLIND_RADIUS_RATIO, 0.33f, EPS);
    }

    @Test
    public void extractorStarAndEjectorPinStayProportionalToDrum() {
        float drum = 100f;
        float outer = drum * RevolverGeometry.STAR_OUTER_TO_DRUM_RATIO;
        float inner = outer * RevolverGeometry.STAR_INNER_TO_OUTER_RATIO;
        float pin = drum * RevolverGeometry.EJECTOR_PIN_TO_DRUM_RATIO;
        float dot = drum * RevolverGeometry.EJECTOR_DOT_TO_DRUM_RATIO;
        assertEquals(13.2f, outer, EPS);
        assertEquals(7.656f, inner, EPS);
        assertEquals(3.8f, pin, EPS);
        assertEquals(0.9f, dot, EPS);
        assertTrue(dot < pin && pin < inner && inner < outer);
        assertTrue("Star stays clear of cartridge chambers", outer < drum
                * (RevolverGeometry.CHAMBER_ORBIT_TO_DRUM_RATIO
                - RevolverGeometry.CHAMBER_RADIUS_TO_DRUM_RATIO));
    }

    @Test
    public void rejectsInvalidRadii() {
        assertThrows(IllegalArgumentException.class, () -> RevolverGeometry.primerRadius(0f, true));
        assertThrows(IllegalArgumentException.class,
                () -> RevolverGeometry.primerRadius(-1f, false));
        assertThrows(IllegalArgumentException.class, () -> RevolverGeometry.fluteValleyRadius(0f));
        assertThrows(IllegalArgumentException.class, () -> RevolverGeometry.fluteDepth(-5f));
    }
}
