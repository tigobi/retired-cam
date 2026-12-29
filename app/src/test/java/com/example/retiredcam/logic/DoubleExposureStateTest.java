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
            if (style == FilmStyle.DOUBLE_EXPOSURE) {
                continue;
            }
            assertEquals(DoubleExposureState.Plan.SINGLE, state.planFor(true, style));
            assertEquals(DoubleExposureState.Plan.SINGLE, state.planFor(false, style));
        }
        assertFalse(state.hasPendingFirstExposure());
        assertFalse(state.clear());
    }

    @Test
    public void liveDoubleExposureRequiresTwoTapsAndClearsAfterCommitOrCancel() {
        DoubleExposureState state = new DoubleExposureState();
        assertEquals(DoubleExposureState.Plan.LIVE_FIRST,
                state.planFor(true, FilmStyle.DOUBLE_EXPOSURE));
        assertTrue(state.markFirstExposureCaptured());
        assertTrue(state.hasPendingFirstExposure());
        assertEquals(DoubleExposureState.Plan.LIVE_SECOND,
                state.planFor(true, FilmStyle.DOUBLE_EXPOSURE));

        // A second first-exposure marker cannot overwrite an already armed pair.
        assertFalse(state.markFirstExposureCaptured());
        assertEquals(DoubleExposureState.Plan.LIVE_SECOND,
                state.planFor(true, FilmStyle.DOUBLE_EXPOSURE));

        assertTrue(state.clear());
        assertFalse(state.hasPendingFirstExposure());
        assertEquals(DoubleExposureState.Plan.LIVE_FIRST,
                state.planFor(true, FilmStyle.DOUBLE_EXPOSURE));

        // Re-arming after a cancellation starts a fresh pair; clearing idle is harmless.
        assertTrue(state.markFirstExposureCaptured());
        assertTrue(state.clear());
        assertFalse(state.clear());
    }

    @Test
    public void blindDoubleExposureAlwaysPlansAutomaticBurstWithoutPendingState() {
        DoubleExposureState state = new DoubleExposureState();
        assertEquals(DoubleExposureState.Plan.BLIND_BURST,
                state.planFor(false, FilmStyle.DOUBLE_EXPOSURE));
        assertFalse(state.hasPendingFirstExposure());
        assertFalse(state.clear());

        // Pending LIVE state never leaks into BLIND planning.
        assertTrue(state.markFirstExposureCaptured());
        assertEquals(DoubleExposureState.Plan.BLIND_BURST,
                state.planFor(false, FilmStyle.DOUBLE_EXPOSURE));
        assertTrue(state.clear());
    }

    @Test
    public void styleMustNotBeNull() {
        DoubleExposureState state = new DoubleExposureState();
        assertThrows(NullPointerException.class, () -> state.planFor(true, null));
        assertThrows(NullPointerException.class, () -> state.planFor(false, null));
    }
}
