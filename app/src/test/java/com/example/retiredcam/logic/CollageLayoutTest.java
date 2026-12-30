package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class CollageLayoutTest {

    @Test
    public void rejectsFrameCountsOutsideFourToSix() {
        assertThrows(IllegalArgumentException.class, () -> new CollageLayout(3));
        assertThrows(IllegalArgumentException.class, () -> new CollageLayout(7));
        assertThrows(IllegalArgumentException.class, () -> new CollageLayout(0));
        assertThrows(IllegalArgumentException.class, () -> CollageLayout.frameLabel(-1));
        assertThrows(IllegalArgumentException.class, () -> CollageLayout.frameLabel(6));
    }

    @Test
    public void frameLabelsAreCleanTwoDigitNumbersWithoutLetterSuffix() {
        assertEquals("01", CollageLayout.frameLabel(0));
        assertEquals("02", CollageLayout.frameLabel(1));
        assertEquals("05", CollageLayout.frameLabel(4));
        assertEquals("06", CollageLayout.frameLabel(5));
    }

    @Test
    public void layoutUsesTwoColumnsAndTwoOrThreeRowsAt1600px() {
        assertEquals(1600, CollageLayout.SHEET_WIDTH);
        assertEquals(88, CollageLayout.OUTER_MARGIN);
        assertEquals(56, CollageLayout.COLUMN_GAP);
        assertEquals(72, CollageLayout.ROW_GAP);
        assertEquals(684, CollageLayout.SLOT_SIZE);

        CollageLayout four = new CollageLayout(4);
        CollageLayout five = new CollageLayout(5);
        CollageLayout six = new CollageLayout(6);
        assertEquals(2, four.getRowCount());
        assertEquals(3, five.getRowCount());
        assertEquals(3, six.getRowCount());
        assertEquals(1840, four.getSheetHeight());
        assertEquals(2656, five.getSheetHeight());
        assertEquals(2656, six.getSheetHeight());
        assertEquals(1704, four.getFooterDividerY());
        assertEquals(1752, four.getFooterBaselineY());
    }

    @Test
    public void slotsFollowExactMarginsGapsAndNeverOverlap() {
        for (int count = 4; count <= 6; count++) {
            CollageLayout layout = new CollageLayout(count);
            List<CollageLayout.FrameSlot> slots = layout.getFrameSlots();
            assertEquals(count, slots.size());
            for (int i = 0; i < count; i++) {
                CollageLayout.FrameSlot slot = slots.get(i);
                CollageLayout.Rect rect = slot.getSlotRect();
                assertEquals(i, slot.getIndex());
                assertEquals(CollageLayout.frameLabel(i), slot.getFrameLabel());
                assertEquals(684, rect.getWidth());
                assertEquals(684, rect.getHeight());
                int expectedLeft = CollageLayout.OUTER_MARGIN
                        + (i % 2) * (CollageLayout.SLOT_SIZE + CollageLayout.COLUMN_GAP);
                int expectedTop = CollageLayout.OUTER_MARGIN
                        + (i / 2) * CollageLayout.ROW_PITCH;
                assertEquals(expectedLeft, rect.getLeft());
                assertEquals(expectedTop, rect.getTop());
                assertEquals(expectedLeft, slot.getCaptionX());
                assertEquals(rect.getBottom() + CollageLayout.CAPTION_BASELINE_OFFSET,
                        slot.getCaptionBaselineY());
                if (i % 2 == 1) {
                    CollageLayout.Rect leftSlot = slots.get(i - 1).getSlotRect();
                    assertEquals(CollageLayout.COLUMN_GAP, rect.getLeft() - leftSlot.getRight());
                }
                if (i >= 2) {
                    CollageLayout.Rect above = slots.get(i - 2).getSlotRect();
                    assertEquals(CollageLayout.CAPTION_AREA + CollageLayout.ROW_GAP,
                            rect.getTop() - above.getBottom());
                }
                assertFalse(rect.getLeft() < CollageLayout.OUTER_MARGIN);
                assertTrue(rect.getRight() <= CollageLayout.SHEET_WIDTH - CollageLayout.OUTER_MARGIN);
                assertTrue(slot.getCaptionBaselineY() < layout.getFooterDividerY());
            }
        }
    }

    @Test
    public void footerSitsBelowLastCaptionInsideOuterMargin() {
        CollageLayout layout = new CollageLayout(6);
        assertEquals(CollageLayout.OUTER_MARGIN, layout.getFooterLeft());
        assertEquals(CollageLayout.SHEET_WIDTH - CollageLayout.OUTER_MARGIN,
                layout.getFooterRight());
        assertTrue(layout.getFooterBaselineY() > layout.getFooterDividerY());
        assertTrue(layout.getFooterBaselineY() < layout.getSheetHeight());
        CollageLayout.FrameSlot last = layout.getFrameSlots().get(5);
        assertTrue(last.getCaptionBaselineY() < layout.getFooterDividerY());
    }

    @Test
    public void centerInsidePreservesAspectAcrossAllSupportedRatios() {
        CollageLayout.Rect slot = new CollageLayout.Rect(88, 88, 684, 684);
        assertEquals(new CollageLayout.Rect(88, 88, 684, 684),
                CollageLayout.centerInside(slot, 1600, 1600));
        assertEquals(new CollageLayout.Rect(88, 202, 684, 456),
                CollageLayout.centerInside(slot, 684, 456));
        assertEquals(new CollageLayout.Rect(88, 202, 684, 456),
                CollageLayout.centerInside(slot, 640, 427));
        assertEquals(new CollageLayout.Rect(202, 88, 456, 684),
                CollageLayout.centerInside(slot, 456, 684));
        assertEquals(new CollageLayout.Rect(202, 88, 456, 684),
                CollageLayout.centerInside(slot, 320, 480));
        assertEquals(new CollageLayout.Rect(88, 173, 684, 513),
                CollageLayout.centerInside(slot, 684, 513));
        assertEquals(new CollageLayout.Rect(173, 88, 513, 684),
                CollageLayout.centerInside(slot, 513, 684));
        assertEquals(new CollageLayout.Rect(173, 88, 513, 684),
                CollageLayout.centerInside(slot, 480, 640));
        assertEquals(new CollageLayout.Rect(88, 237, 684, 385),
                CollageLayout.centerInside(slot, 640, 360));
        assertEquals(new CollageLayout.Rect(237, 88, 385, 684),
                CollageLayout.centerInside(slot, 360, 640));
    }

    @Test
    public void rejectsInvalidCenterInsideInput() {
        CollageLayout.Rect slot = new CollageLayout.Rect(0, 0, 100, 100);
        assertThrows(IllegalArgumentException.class, () -> CollageLayout.centerInside(slot, 0, 100));
        assertThrows(IllegalArgumentException.class, () -> CollageLayout.centerInside(slot, 100, -1));
    }

    @Test
    public void geometryCollectionsAreUnmodifiable() {
        CollageLayout layout = new CollageLayout(5);
        assertThrows(UnsupportedOperationException.class,
                () -> layout.getFrameSlots().add(layout.getFrameSlots().get(0)));
    }
}
