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
    public void canonicalOrderAndAdvanceWrapAround() {
        ChamberManager manager = new ChamberManager();

        assertEquals(0, manager.getCurrentIndex());
        assertEquals(FilmStyle.CCD_2005, manager.getCurrentStyle());
        assertArrayEquals(FilmStyle.values(), manager.getChambers());

        for (int i = 1; i < ChamberManager.CHAMBER_COUNT; i++) {
            assertEquals(FilmStyle.values()[i], manager.advance());
            assertEquals(i, manager.getCurrentIndex());
        }
        assertEquals(FilmStyle.CCD_2005, manager.advance());
        assertEquals(0, manager.getCurrentIndex());
    }

    @Test
    public void setChamberSelectsExactIndexAndRejectsOutOfRange() {
        ChamberManager manager = new ChamberManager();

        manager.setChamber(5);
        assertEquals(5, manager.getCurrentIndex());
        assertEquals(FilmStyle.DOUBLE_EXPOSURE, manager.getCurrentStyle());

        manager.setChamber(0);
        assertEquals(FilmStyle.CCD_2005, manager.getCurrentStyle());
        manager.advance();
        manager.advance();
        assertEquals(FilmStyle.HARD_BW, manager.advance());

        assertThrows(IllegalArgumentException.class, () -> manager.setChamber(-1));
        assertThrows(IllegalArgumentException.class, () -> manager.setChamber(6));
        assertThrows(IllegalArgumentException.class, () -> manager.getChamberStyle(-1));
        assertThrows(IllegalArgumentException.class, () -> manager.getChamberStyle(6));
    }

    @Test
    public void shuffleIsACompletePermutationForManySeeds() {
        EnumSet<FilmStyle> all = EnumSet.allOf(FilmStyle.class);
        ChamberManager manager = new ChamberManager();

        for (int seed = 0; seed < 250; seed++) {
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
    public void shuffleResetsSelectionAndIsDeterministicForEqualSeeds() {
        ChamberManager first = new ChamberManager();
        ChamberManager second = new ChamberManager();
        first.setChamber(4);

        first.shuffle(new Random(42L));
        second.shuffle(new Random(42L));

        assertEquals(0, first.getCurrentIndex());
        assertArrayEquals(second.getChambers(), first.getChambers());

        // A different seed should eventually produce a different layout.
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
        ChamberManager manager = new ChamberManager();
        assertEquals(0, manager.getSpentCount());
        for (int i = 0; i < ChamberManager.CHAMBER_COUNT; i++) {
            assertFalse(manager.isChamberSpent(i));
        }

        manager.setChamber(2);
        manager.markCurrentSpent();
        assertEquals(1, manager.getSpentCount());
        assertTrue(manager.isChamberSpent(2));
        assertFalse(manager.isChamberSpent(1));

        FilmStyle next = manager.advance();
        assertEquals(FilmStyle.HARD_BW, next);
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
    public void exposedArrayIsDefensiveCopy() {
        ChamberManager manager = new ChamberManager();
        FilmStyle[] copy = manager.getChambers();
        copy[0] = FilmStyle.HARD_BW;

        assertEquals(FilmStyle.CCD_2005, manager.getCurrentStyle());
        assertEquals(FilmStyle.CCD_2005, manager.getChamberStyle(0));
    }
}
