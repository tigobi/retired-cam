package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ContactSheetLayoutTest {

    @Test
    public void rejectsFrameCountsOutsideFourToSix() {
        assertThrows(IllegalArgumentException.class, () -> new ContactSheetLayout(3));
        assertThrows(IllegalArgumentException.class, () -> new ContactSheetLayout(7));
        assertThrows(IllegalArgumentException.class, () -> new ContactSheetLayout(0));
        assertThrows(IllegalArgumentException.class, () -> ContactSheetLayout.frameLabel(-1));
        assertThrows(IllegalArgumentException.class, () -> ContactSheetLayout.frameLabel(6));
    }

    @Test
    public void frameLabelsRunFrom01ATo06A() {
        assertEquals("01A", ContactSheetLayout.frameLabel(0));
        assertEquals("02A", ContactSheetLayout.frameLabel(1));
        assertEquals("05A", ContactSheetLayout.frameLabel(4));
        assertEquals("06A", ContactSheetLayout.frameLabel(5));
    }

    @Test
    public void rowCountsAndDynamicSheetHeightsAreStable() {
        ContactSheetLayout four = new ContactSheetLayout(4);
        ContactSheetLayout five = new ContactSheetLayout(5);
        ContactSheetLayout six = new ContactSheetLayout(6);
        assertEquals(2, four.getRowCount());
        assertEquals(3, five.getRowCount());
        assertEquals(3, six.getRowCount());
        assertEquals(1600, four.getSheetWidth());
        assertEquals(2204, four.getSheetHeight());
        assertEquals(3136, five.getSheetHeight());
        assertEquals(3136, six.getSheetHeight());
        int expectedHeight = ContactSheetLayout.CONTENT_TOP
                + (four.getRowCount() - 1) * ContactSheetLayout.ROW_PITCH
                + ContactSheetLayout.IMAGE_HEIGHT + ContactSheetLayout.STYLE_BASELINE_OFFSET
                + ContactSheetLayout.BOTTOM_BAND_SPACE;
        assertEquals(expectedHeight, four.getSheetHeight());
    }

    @Test
    public void slotsUseTwoFixedColumnsAndNeverOverlap() {
        for (int count = 4; count <= 6; count++) {
            ContactSheetLayout layout = new ContactSheetLayout(count);
            List<ContactSheetLayout.FrameSlot> slots = layout.getFrameSlots();
            assertEquals(count, slots.size());
            for (int i = 0; i < count; i++) {
                ContactSheetLayout.FrameSlot slot = slots.get(i);
                ContactSheetLayout.Rect rect = slot.getImageRect();
                assertEquals(i, slot.getIndex());
                assertEquals(ContactSheetLayout.frameLabel(i), slot.getFrameLabel());
                assertEquals(600, rect.getWidth());
                assertEquals(800, rect.getHeight());
                assertEquals(i / 2, (rect.getTop() - ContactSheetLayout.CONTENT_TOP) / ContactSheetLayout.ROW_PITCH);
                int expectedLeft = ContactSheetLayout.OUTER_MARGIN_X
                        + (i % 2) * (ContactSheetLayout.IMAGE_WIDTH + ContactSheetLayout.COLUMN_GAP);
                assertEquals(expectedLeft, rect.getLeft());
                assertEquals(152, ContactSheetLayout.OUTER_MARGIN_X);
                assertTrue(rect.getLeft() >= 0);
                assertTrue(rect.getRight() <= layout.getSheetWidth());
                assertTrue(rect.getBottom() < layout.getSheetHeight());
                assertEquals(rect.getLeft(), slot.getNumberX());
                assertEquals(rect.getLeft(), slot.getStyleX());
                assertEquals(rect.getBottom() + ContactSheetLayout.NUMBER_BASELINE_OFFSET,
                        slot.getNumberBaselineY());
                assertEquals(rect.getBottom() + ContactSheetLayout.STYLE_BASELINE_OFFSET,
                        slot.getStyleBaselineY());
                assertTrue(slot.getNumberBaselineY() < slot.getStyleBaselineY());
                if (i > 0) {
                    ContactSheetLayout.Rect previous = slots.get(i - 1).getImageRect();
                    assertFalse(rect.getLeft() < previous.getRight() && rect.getTop() < previous.getBottom());
                }
                if (i + 2 < count) {
                    ContactSheetLayout.Rect nextRow = slots.get(i + 2).getImageRect();
                    assertTrue(slot.getStyleBaselineY() < nextRow.getTop());
                }
            }
            ContactSheetLayout.FrameSlot last = slots.get(count - 1);
            assertTrue(last.getStyleBaselineY() < layout.getSheetHeight());
        }
    }

    @Test
    public void headerSitsBetweenTopSprocketsAndFirstFrame() {
        ContactSheetLayout layout = new ContactSheetLayout(6);
        assertTrue(layout.getHeaderLeft() >= 0);
        assertTrue(layout.getHeaderRight() <= layout.getSheetWidth());
        assertTrue(layout.getHeaderLeft() < layout.getHeaderRight());
        assertTrue(layout.getHeaderBaselineY() > ContactSheetLayout.SPROCKET_TOP_Y + ContactSheetLayout.SPROCKET_HOLE_HEIGHT);
        assertTrue(layout.getHeaderBaselineY() < layout.getHeaderRuleY());
        assertTrue(layout.getHeaderRuleY() < layout.getFrameSlots().get(0).getImageRect().getTop());
    }

    @Test
    public void sprocketHolesAreTwelvePerBandAndInsideSheet() {
        for (int count = 4; count <= 6; count++) {
            ContactSheetLayout layout = new ContactSheetLayout(count);
            List<ContactSheetLayout.Rect> holes = layout.getSprocketHoles();
            assertEquals(24, holes.size());
            Set<Integer> xPositions = new HashSet<>();
            int topBandCount = 0;
            int bottomBandCount = 0;
            for (ContactSheetLayout.Rect hole : holes) {
                assertTrue(hole.getLeft() >= 0);
                assertTrue(hole.getRight() <= layout.getSheetWidth());
                assertTrue(hole.getTop() >= 0);
                assertTrue(hole.getBottom() <= layout.getSheetHeight());
                assertEquals(68, hole.getWidth());
                assertEquals(44, hole.getHeight());
                if (hole.getTop() == ContactSheetLayout.SPROCKET_TOP_Y) {
                    topBandCount++;
                    xPositions.add(hole.getLeft());
                } else {
                    bottomBandCount++;
                    assertEquals(layout.getSheetHeight() - ContactSheetLayout.SPROCKET_BOTTOM_MARGIN
                            - ContactSheetLayout.SPROCKET_HOLE_HEIGHT, hole.getTop());
                }
                assertFalse(hole.contains(layout.getHeaderLeft(), layout.getHeaderBaselineY()));
                for (ContactSheetLayout.FrameSlot slot : layout.getFrameSlots()) {
                    ContactSheetLayout.Rect image = slot.getImageRect();
                    boolean overlaps = hole.getLeft() < image.getRight() && hole.getRight() > image.getLeft()
                            && hole.getTop() < image.getBottom() && hole.getBottom() > image.getTop();
                    assertFalse(overlaps);
                }
            }
            assertEquals(12, topBandCount);
            assertEquals(12, bottomBandCount);
            assertEquals(12, xPositions.size());
        }
    }

    @Test
    public void geometryCollectionsAreUnmodifiable() {
        ContactSheetLayout layout = new ContactSheetLayout(5);
        assertThrows(UnsupportedOperationException.class,
                () -> layout.getFrameSlots().add(layout.getFrameSlots().get(0)));
        assertThrows(UnsupportedOperationException.class,
                () -> layout.getSprocketHoles().add(layout.getSprocketHoles().get(0)));
    }
}
