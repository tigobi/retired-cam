package com.example.retiredcam.logic;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.EnumSet;
import java.util.Random;

public class ChamberManagerTest {

    @Test
    public void startupConstructorShufflesAllSixStylesAndSeedOverloadIsDeterministic() {
        EnumSet<FilmStyle> all = EnumSet.allOf(FilmStyle.class);
        ChamberManager manager = new ChamberManager(42L);
        assertEquals(0, manager.getCurrentIndex());
        assertEquals(ChamberManager.CHAMBER_COUNT, manager.getChambers().length);
        assertEquals(all, EnumSet.copyOf(java.util.Arrays.asList(manager.getChambers())));

        // Starting from canonical internals via an explicit shuffle produces the same layout.
        ChamberManager explicit = new ChamberManager(0L);
        explicit.shuffle(new Random(42L));
        assertArrayEquals(explicit.getChambers(), manager.getChambers());
        assertArrayEquals(new ChamberManager(42L).getChambers(), manager.getChambers());

        // Random production constructors must actually shuffle rather than always stay canonical.
        int nonCanonical = 0;
        for (int i = 0; i < 40; i++) {
            ChamberManager fresh = new ChamberManager();
            EnumSet<FilmStyle> seen = EnumSet.noneOf(FilmStyle.class);
            for (FilmStyle style : fresh.getChambers()) {
                assertTrue(seen.add(style));
            }
            assertEquals(all, seen);
            assertEquals(0, fresh.getCurrentIndex());
            assertEquals(0, fresh.getSpentCount());
            if (!java.util.Arrays.equals(FilmStyle.values(), fresh.getChambers())) {
                nonCanonical++;
            }
        }
        assertTrue("Default constructor should shuffle on startup", nonCanonical > 0);
    }

    @Test
    public void advanceAndAdvanceByWrapAroundPhysicalShuffledOrder() {
        ChamberManager manager = new ChamberManager(7L);
        FilmStyle[] order = manager.getChambers();

        for (int i = 1; i < ChamberManager.CHAMBER_COUNT; i++) {
            assertEquals(order[i], manager.advance());
            assertEquals(i, manager.getCurrentIndex());
        }
        assertEquals(order[0], manager.advance());
        assertEquals(0, manager.getCurrentIndex());

        assertEquals(order[3], manager.advanceBy(3));
        assertEquals(3, manager.getCurrentIndex());
        assertEquals(order[4], manager.advanceBy(7));
        assertEquals(4, manager.getCurrentIndex());
        assertThrows(IllegalArgumentException.class, () -> manager.advanceBy(0));
        assertThrows(IllegalArgumentException.class, () -> manager.advanceBy(-2));
    }

    @Test
    public void setChamberSelectsExactIndexAndRejectsOutOfRange() {
        ChamberManager manager = new ChamberManager(11L);
        FilmStyle[] order = manager.getChambers();

        manager.setChamber(5);
        assertEquals(5, manager.getCurrentIndex());
        assertEquals(order[5], manager.getCurrentStyle());

        manager.setChamber(0);
        assertEquals(order[0], manager.getCurrentStyle());
        manager.advance();
        manager.advance();
        assertEquals(order[3], manager.advance());

        assertThrows(IllegalArgumentException.class, () -> manager.setChamber(-1));
        assertThrows(IllegalArgumentException.class, () -> manager.setChamber(6));
        assertThrows(IllegalArgumentException.class, () -> manager.getChamberStyle(-1));
        assertThrows(IllegalArgumentException.class, () -> manager.getChamberStyle(6));
    }

    @Test
    public void shuffleIsACompletePermutationAndResetsSelectionForManySeeds() {
        EnumSet<FilmStyle> all = EnumSet.allOf(FilmStyle.class);
        ChamberManager manager = new ChamberManager(5L);

        for (int seed = 0; seed < 250; seed++) {
            manager.setChamber(4);
            manager.shuffle(new Random(seed));
            FilmStyle[] chambers = manager.getChambers();

            assertEquals(ChamberManager.CHAMBER_COUNT, chambers.length);
            EnumSet<FilmStyle> seen = EnumSet.noneOf(FilmStyle.class);
            for (FilmStyle style : chambers) {
                assertTrue("Duplicate style in shuffled chamber: " + style, seen.add(style));
            }
            assertEquals(all, seen);
            assertEquals(0, manager.getCurrentIndex());
            assertEquals(chambers[0], manager.getCurrentStyle());
        }
    }

    @Test
    public void shuffleIsDeterministicForEqualSeedsAndResetsPrimers() {
        ChamberManager first = new ChamberManager(1L);
        ChamberManager second = new ChamberManager(2L);
        first.setChamber(4);
        first.markCurrentSpent();

        first.shuffle(new Random(42L));
        second.shuffle(new Random(42L));
        assertEquals(0, first.getCurrentIndex());
        assertEquals(0, first.getSpentCount());
        assertArrayEquals(second.getChambers(), first.getChambers());

        boolean sawDifferentLayout = false;
        FilmStyle[] baseline = first.getChambers();
        for (long seed = 43L; seed < 60L && !sawDifferentLayout; seed++) {
            second.shuffle(new Random(seed));
            for (int i = 0; i < baseline.length; i++) {
                if (baseline[i] != second.getChamberStyle(i)) {
                    sawDifferentLayout = true;
                    break;
                }
            }
        }
        assertTrue(sawDifferentLayout);
    }

    @Test
    public void spentPrimersTrackFiredChambersAndResetOnlyOnReload() {
        ChamberManager manager = new ChamberManager(19L);
        assertEquals(0, manager.getSpentCount());
        for (int i = 0; i < ChamberManager.CHAMBER_COUNT; i++) {
            assertFalse(manager.isChamberSpent(i));
        }

        manager.setChamber(2);
        manager.markCurrentSpent();
        assertEquals(1, manager.getSpentCount());
        assertTrue(manager.isChamberSpent(2));
        assertFalse(manager.isChamberSpent(1));

        manager.advance();
        manager.markCurrentSpent();
        assertEquals(2, manager.getSpentCount());
        assertTrue(manager.isChamberSpent(3));

        // Selecting or spinning a different chamber never makes a spent primer fresh again.
        manager.setChamber(2);
        manager.markCurrentSpent();
        assertEquals(2, manager.getSpentCount());

        manager.shuffle(new Random(7L));
        assertEquals(0, manager.getSpentCount());
        for (int i = 0; i < ChamberManager.CHAMBER_COUNT; i++) {
            assertFalse(manager.isChamberSpent(i));
        }

        manager.setChamber(5);
        manager.markCurrentSpent();
        manager.resetPrimers();
        assertEquals(0, manager.getSpentCount());
        assertFalse(manager.isChamberSpent(5));
        assertThrows(IllegalArgumentException.class, () -> manager.isChamberSpent(6));
    }

    @Test
    public void blindJumpAlwaysUsesTwoToFiveChambersAndNeverSameSlot() {
        ChamberManager manager = new ChamberManager(123L);
        Random random = new Random(987654321L);
        boolean[] sawStep = new boolean[ChamberManager.MAX_BLIND_STEP + 1];

        for (int i = 0; i < 1000; i++) {
            int before = manager.getCurrentIndex();
            int step = manager.advanceBlind(random);
            assertTrue("step=" + step, step >= ChamberManager.MIN_BLIND_STEP
                    && step <= ChamberManager.MAX_BLIND_STEP);
            assertEquals((before + step) % ChamberManager.CHAMBER_COUNT, manager.getCurrentIndex());
            assertTrue(manager.getCurrentIndex() != before);
            sawStep[step] = true;
        }
        for (int step = ChamberManager.MIN_BLIND_STEP; step <= ChamberManager.MAX_BLIND_STEP; step++) {
            assertTrue("Expected blind step " + step + " to occur", sawStep[step]);
        }
        assertEquals(ChamberManager.MIN_BLIND_STEP, 2);
        assertEquals(ChamberManager.MAX_BLIND_STEP, 5);
        assertThrows(NullPointerException.class, () -> manager.advanceBlind(null));
    }

    @Test
    public void exposedArrayIsDefensiveCopy() {
        ChamberManager manager = new ChamberManager(4L);
        FilmStyle original = manager.getChamberStyle(0);
        FilmStyle[] copy = manager.getChambers();
        copy[0] = original == FilmStyle.HARD_BW ? FilmStyle.LOMO_CROSS : FilmStyle.HARD_BW;

        assertEquals(original, manager.getCurrentStyle());
        assertEquals(original, manager.getChamberStyle(0));
    }
}
