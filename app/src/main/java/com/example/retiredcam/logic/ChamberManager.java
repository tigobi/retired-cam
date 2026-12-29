package com.example.retiredcam.logic;

import java.util.Objects;
import java.util.Random;

/**
 * Owns the shuffled order of the six chambers and the currently selected chamber.
 * Pure Java so it can be verified on the host JVM.
 */
public final class ChamberManager {
    public static final int CHAMBER_COUNT = 6;

    private final FilmStyle[] chambers = new FilmStyle[CHAMBER_COUNT];
    private int currentIndex;

    public ChamberManager() {
        resetToCanonicalOrder();
    }

    public FilmStyle getCurrentStyle() {
        return chambers[currentIndex];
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
        currentIndex = (currentIndex + 1) % CHAMBER_COUNT;
        return chambers[currentIndex];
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
    }

    private void resetToCanonicalOrder() {
        FilmStyle[] styles = FilmStyle.values();
        System.arraycopy(styles, 0, chambers, 0, Math.min(styles.length, CHAMBER_COUNT));
        currentIndex = 0;
    }

    private static void checkIndex(int index) {
        if (index < 0 || index >= CHAMBER_COUNT) {
            throw new IllegalArgumentException("Chamber index must be in [0, 5]: " + index);
        }
    }
}
