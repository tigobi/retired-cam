package com.example.retiredcam.logic;

import java.util.Objects;

/**
 * Pure session state for the HOLGA_2X double-exposure camera.
 *
 * <p>LIVE uses a true two-tap sequence: the first exposure is retained in memory and the next tap
 * commits the pair. BLIND always uses an automatic rapid double-burst because the user cannot see
 * that the 2x style is armed. All state is process-session only and cleared on cancellation.</p>
 */
public final class DoubleExposureState {

    public enum Plan {
        SINGLE,
        LIVE_FIRST,
        LIVE_SECOND,
        BLIND_BURST
    }

    private boolean pendingFirstExposure;

    public Plan planFor(boolean liveMode, FilmStyle style) {
        Objects.requireNonNull(style, "style");
        if (!style.isDoubleExposure()) {
            return Plan.SINGLE;
        }
        if (!liveMode) {
            return Plan.BLIND_BURST;
        }
        return pendingFirstExposure ? Plan.LIVE_SECOND : Plan.LIVE_FIRST;
    }

    /**
     * Records that LIVE exposure 1 is held in memory. Returns false if one is already pending.
     */
    public boolean markFirstExposureCaptured() {
        if (pendingFirstExposure) {
            return false;
        }
        pendingFirstExposure = true;
        return true;
    }

    public boolean hasPendingFirstExposure() {
        return pendingFirstExposure;
    }

    /**
     * Clears the pending LIVE exposure. Returns true when an armed first exposure was discarded.
     */
    public boolean clear() {
        boolean hadPending = pendingFirstExposure;
        pendingFirstExposure = false;
        return hadPending;
    }
}
