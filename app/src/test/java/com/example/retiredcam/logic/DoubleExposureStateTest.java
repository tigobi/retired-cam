package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class DoubleExposureStateTest {

    @Test
    public void nonDoubleStylesAlwaysUseSingleExposure() {
        DoubleExposureState state = new DoubleExposureState();
        for (FilmStyle style : FilmStyle.values()) {
            if (style.isDoubleExposure()) {
                continue;
            }
            assertEquals(DoubleExposureState.Plan.SINGLE, state.planFor(style));
        }
        assertFalse(state.hasPendingFirstExposure());
        assertFalse(state.clear());
    }

    @Test
    public void liveDoubleExposureRequiresTwoTapsAndClearsAfterCommitOrCancel() {
        DoubleExposureState state = new DoubleExposureState();
        assertEquals(DoubleExposureState.Plan.LIVE_FIRST,
                state.planFor(FilmStyle.HOLGA_2X));
        assertTrue(state.markFirstExposureCaptured());
        assertTrue(state.hasPendingFirstExposure());
        assertEquals(DoubleExposureState.Plan.LIVE_SECOND,
                state.planFor(FilmStyle.HOLGA_2X));

        // A second first-exposure marker cannot overwrite an already armed pair.
        assertFalse(state.markFirstExposureCaptured());
        assertEquals(DoubleExposureState.Plan.LIVE_SECOND,
                state.planFor(FilmStyle.HOLGA_2X));

        assertTrue(state.clear());
        assertFalse(state.hasPendingFirstExposure());
        assertEquals(DoubleExposureState.Plan.LIVE_FIRST,
                state.planFor(FilmStyle.HOLGA_2X));

        // Re-arming after a cancellation starts a fresh pair; clearing idle is harmless.
        assertTrue(state.markFirstExposureCaptured());
        assertTrue(state.clear());
        assertFalse(state.clear());
    }

    @Test
    public void styleMustNotBeNull() {
        DoubleExposureState state = new DoubleExposureState();
        assertThrows(NullPointerException.class, () -> state.planFor(null));
    }
}
