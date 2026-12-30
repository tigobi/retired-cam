package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public class GallerySelectionStateTest {

    @Test
    public void enterEmptyAndLongPressEntryBehaveCorrectly() {
        GallerySelectionState state = new GallerySelectionState();
        assertFalse(state.isActive());
        assertFalse(state.isShareEnabled());
        assertFalse(state.isDeleteEnabled());
        assertFalse(state.toggle(1));

        state.enterEmpty();
        assertTrue(state.isActive());
        assertEquals(0, state.getCount());
        assertFalse(state.isShareEnabled());
        assertFalse(state.isDeleteEnabled());
        assertFalse(state.isCollageEligible());

        state.exit();
        state.enterWith(3);
        assertTrue(state.isActive());
        assertEquals(1, state.getCount());
        assertTrue(state.isSelected(3));
        assertEquals(1, state.getBadgeOrder(3));
        assertTrue(state.isShareEnabled());
        assertTrue(state.isDeleteEnabled());
        assertFalse(state.isCollageEligible());
    }

    @Test
    public void toggleTracksCountOrderAndPreservesInsertionOrder() {
        GallerySelectionState state = new GallerySelectionState();
        state.enterEmpty();
        assertTrue(state.toggle(5));
        assertTrue(state.toggle(1));
        assertTrue(state.toggle(9));
        assertEquals(3, state.getCount());
        assertEquals(1, state.getBadgeOrder(5));
        assertEquals(2, state.getBadgeOrder(1));
        assertEquals(3, state.getBadgeOrder(9));
        assertEquals(0, state.getBadgeOrder(2));
        assertEquals(Arrays.asList(5, 1, 9), state.getSelectedPositions());

        assertFalse(state.toggle(1));
        assertEquals(2, state.getCount());
        assertEquals(1, state.getBadgeOrder(5));
        assertEquals(2, state.getBadgeOrder(9));

        assertTrue(state.toggle(1));
        assertEquals(3, state.getCount());
        assertEquals(3, state.getBadgeOrder(1));
    }

    @Test
    public void collageEligibilityIsExactlyFourToSixSelectedPhotos() {
        GallerySelectionState state = new GallerySelectionState();
        state.enterEmpty();
        for (int i = 0; i < 10; i++) {
            state.toggle(i);
            boolean expected = i + 1 >= 4 && i + 1 <= 6;
            assertEquals("count=" + (i + 1), expected, state.isCollageEligible());
            assertTrue("share always enabled for non-empty selection", state.isShareEnabled());
            assertTrue("delete always enabled for non-empty selection", state.isDeleteEnabled());
        }
        for (int i = 9; i >= 0; i--) {
            state.toggle(i);
            int count = state.getCount();
            boolean expected = count >= 4 && count <= 6;
            assertEquals("count=" + count, expected, state.isCollageEligible());
        }
    }

    @Test
    public void selectionBeyondSixStillAllowsShareAndDelete() {
        GallerySelectionState state = new GallerySelectionState();
        state.enterEmpty();
        for (int i = 0; i < 9; i++) {
            state.select(i);
        }
        assertEquals(9, state.getCount());
        assertFalse(state.isCollageEligible());
        assertTrue(state.isShareEnabled());
        assertTrue(state.isDeleteEnabled());
        state.select(9);
        state.select(9);
        assertEquals(10, state.getCount());
        assertEquals(10, state.getBadgeOrder(9));
    }

    @Test
    public void exitClearsSelectionAndDisablesActions() {
        GallerySelectionState state = new GallerySelectionState();
        state.enterWith(0);
        state.select(1);
        state.select(2);
        state.select(3);
        assertTrue(state.isCollageEligible());
        state.exit();
        assertFalse(state.isActive());
        assertEquals(0, state.getCount());
        assertFalse(state.isSelected(0));
        assertFalse(state.isCollageEligible());
        assertFalse(state.isShareEnabled());
        assertFalse(state.isDeleteEnabled());
        assertFalse(state.toggle(0));
    }
}
