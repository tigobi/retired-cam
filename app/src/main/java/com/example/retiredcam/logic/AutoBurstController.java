package com.example.retiredcam.logic;

/**
 * Pure session state for the automatic 650ms HOLGA 2x double-exposure burst.
 */
public final class AutoBurstController {
    public static final long BURST_DELAY_MS = 650L;

    public enum Phase {
        IDLE,
        WAITING_FOR_FIRST,
        WAITING_FOR_SECOND
    }

    private Phase phase = Phase.IDLE;
    private int generation;

    public int beginBurst() {
        if (phase != Phase.IDLE) {
            return -1;
        }
        generation++;
        phase = Phase.WAITING_FOR_FIRST;
        return generation;
    }

    public boolean isBurstInProgress() {
        return phase != Phase.IDLE;
    }

    public boolean isActive(int sessionId) {
        return sessionId == generation && phase != Phase.IDLE;
    }

    public boolean isWaitingForFirst(int sessionId) {
        return sessionId == generation && phase == Phase.WAITING_FOR_FIRST;
    }

    public boolean isWaitingForSecond(int sessionId) {
        return sessionId == generation && phase == Phase.WAITING_FOR_SECOND;
    }

    /**
     * Marks Shot 1 as received so Shot 2 can be scheduled after the 650ms burst window.
     */
    public boolean onFirstFrameCaptured(int sessionId) {
        if (!isWaitingForFirst(sessionId)) {
            return false;
        }
        phase = Phase.WAITING_FOR_SECOND;
        return true;
    }

    /**
     * Marks Shot 2 handoff complete and returns the controller to idle.
     */
    public boolean finishBurst(int sessionId) {
        if (!isWaitingForSecond(sessionId)) {
            return false;
        }
        phase = Phase.IDLE;
        return true;
    }

    /**
     * Cancels any in-progress burst and invalidates all older session tokens.
     */
    public int cancel() {
        phase = Phase.IDLE;
        generation++;
        return generation;
    }

    public int getGeneration() {
        return generation;
    }
}
