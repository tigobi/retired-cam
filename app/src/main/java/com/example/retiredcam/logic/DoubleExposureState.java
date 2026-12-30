package com.example.retiredcam.logic;

import java.util.Objects;

/**
 * Pure session state for the HOLGA_2X double-exposure camera.
 *
 * <p>A true two-tap sequence: the first exposure is retained in memory and the next tap commits
 * the pair. All state is process-session only and cleared on cancellation.</p>
 */
public final class DoubleExposureState {

    public enum Plan {
        SINGLE,
        LIVE_FIRST,
        LIVE_SECOND
    }

    private boolean pendingFirstExposure;

    public Plan planFor(FilmStyle style) {
        Objects.requireNonNull(style, "style");
        if (!style.isDoubleExposure()) {
            return Plan.SINGLE;
        }
        return pendingFirstExposure ? Plan.LIVE_SECOND : Plan.LIVE_FIRST;
    }

    /**
     * Records that exposure 1 is held in memory. Returns false if one is already pending.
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
     * Clears the pending first exposure. Returns true when an armed exposure was discarded.
     */
    public boolean clear() {
        boolean hadPending = pendingFirstExposure;
        pendingFirstExposure = false;
        return hadPending;
    }
}
