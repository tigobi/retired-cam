package com.example.retiredcam.logic;

import java.util.Objects;
import java.util.Random;

/**
 * Owns the shuffled order of the six chambers and the currently selected chamber.
 * Pure Java so it can be verified on the host JVM.
 */
public final class ChamberManager {
    public static final int CHAMBER_COUNT = 6;
    public static final int MIN_BLIND_STEP = 2;
    public static final int MAX_BLIND_STEP = 5;

    private final FilmStyle[] chambers = new FilmStyle[CHAMBER_COUNT];
    private final boolean[] spentPrimers = new boolean[CHAMBER_COUNT];
    private int currentIndex;

    /**
     * Production constructor: shuffles all six styles on initial app startup.
     */
    public ChamberManager() {
        this(new Random());
    }

    /**
     * Deterministic constructor for reproducible unit tests.
     */
    public ChamberManager(long seed) {
        this(new Random(seed));
    }

    public ChamberManager(Random random) {
        Objects.requireNonNull(random, "random");
        shuffle(random);
    }

    public FilmStyle getCurrentStyle() {
        return chambers[currentIndex];
    }

    /**
     * Marks the chamber currently under the firing pin as fired since the last reload.
     */
    public void markCurrentSpent() {
        spentPrimers[currentIndex] = true;
    }

    public boolean isChamberSpent(int index) {
        checkIndex(index);
        return spentPrimers[index];
    }

    public int getSpentCount() {
        int count = 0;
        for (boolean spent : spentPrimers) {
            if (spent) {
                count++;
            }
        }
        return count;
    }

    /**
     * Reload replaces all six cartridges, so every primer is fresh again.
     */
    public void resetPrimers() {
        for (int i = 0; i < spentPrimers.length; i++) {
            spentPrimers[i] = false;
        }
    }

    public int getCurrentIndex() {
        return currentIndex;
    }

    public FilmStyle getChamberStyle(int index) {
        checkIndex(index);
        return chambers[index];
    }

    public FilmStyle[] getChambers() {
        return chambers.clone();
    }

    /**
     * Moves the index notch to the next physical chamber, wrapping from 5 to 0.
     */
    public FilmStyle advance() {
        return advanceBy(1);
    }

    /**
     * Moves clockwise by an explicit number of physical chambers (wrapping around six).
     */
    public FilmStyle advanceBy(int steps) {
        if (steps <= 0) {
            throw new IllegalArgumentException("steps must be positive: " + steps);
        }
        currentIndex = (currentIndex + steps) % CHAMBER_COUNT;
        return getCurrentStyle();
    }

    /**
     * BLIND mode post-shot jump: advances by a random 2-5 chambers and returns that step count.
     * The step can never be 0 or 1, so the next shot never lands on the same or predictable slot.
     */
    public int advanceBlind(Random random) {
        Objects.requireNonNull(random, "random");
        int step = MIN_BLIND_STEP + random.nextInt(MAX_BLIND_STEP - MIN_BLIND_STEP + 1);
        advanceBy(step);
        return step;
    }

    public void setChamber(int index) {
        checkIndex(index);
        currentIndex = index;
    }

    /**
     * Fisher-Yates shuffle of all six styles and reset of the index to chamber 0.
     */
    public void shuffle(Random random) {
        Objects.requireNonNull(random, "random");
        resetToCanonicalOrder();
        for (int i = CHAMBER_COUNT - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            FilmStyle swap = chambers[i];
            chambers[i] = chambers[j];
            chambers[j] = swap;
        }
        currentIndex = 0;
        resetPrimers();
    }

    private void resetToCanonicalOrder() {
        FilmStyle[] styles = FilmStyle.values();
        System.arraycopy(styles, 0, chambers, 0, Math.min(styles.length, CHAMBER_COUNT));
        currentIndex = 0;
        resetPrimers();
    }

    private static void checkIndex(int index) {
        if (index < 0 || index >= CHAMBER_COUNT) {
            throw new IllegalArgumentException("Chamber index must be in [0, 5]: " + index);
        }
    }
}
