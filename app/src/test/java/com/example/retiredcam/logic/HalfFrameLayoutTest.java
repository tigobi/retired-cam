package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HalfFrameLayoutTest {

    @Test
    public void portraitHalvesFormEvenHorizontalDiptychs() {
        HalfFrameLayout p480 = HalfFrameLayout.forPreset(ResolutionPreset.P480, false);
        assertEquals(360, p480.getHalfWidth());
        assertEquals(480, p480.getHalfHeight());
        assertEquals(14, p480.getDividerWidth());
        assertEquals(734, p480.getOutputWidth());
        assertEquals(480, p480.getOutputHeight());
        assertEquals(374, p480.getSecondHalfLeft());
        assertEquals(0, p480.getSecondHalfTop());
        assertFalse(p480.isLandscape());

        HalfFrameLayout p720 = HalfFrameLayout.forPreset(ResolutionPreset.P720, false);
        assertEquals(540, p720.getHalfWidth());
        assertEquals(720, p720.getHalfHeight());
        assertEquals(20, p720.getDividerWidth());
        assertEquals(1100, p720.getOutputWidth());

        HalfFrameLayout p1080 = HalfFrameLayout.forPreset(ResolutionPreset.P1080, false);
        assertEquals(810, p1080.getHalfWidth());
        assertEquals(1080, p1080.getHalfHeight());
        assertEquals(28, p1080.getDividerWidth());
        assertEquals(1648, p1080.getOutputWidth());
    }

    @Test
    public void landscapeHalvesFormEvenVerticalDiptychs() {
        HalfFrameLayout p480 = HalfFrameLayout.forPreset(ResolutionPreset.P480, true);
        assertEquals(480, p480.getHalfWidth());
        assertEquals(360, p480.getHalfHeight());
        assertEquals(14, p480.getDividerHeight());
        assertEquals(480, p480.getOutputWidth());
        assertEquals(734, p480.getOutputHeight());
        assertEquals(0, p480.getSecondHalfLeft());
        assertEquals(374, p480.getSecondHalfTop());
        assertTrue(p480.isLandscape());

        HalfFrameLayout p720 = HalfFrameLayout.forPreset(ResolutionPreset.P720, true);
        assertEquals(720, p720.getHalfWidth());
        assertEquals(540, p720.getHalfHeight());
        assertEquals(20, p720.getDividerHeight());
        assertEquals(1100, p720.getOutputHeight());

        HalfFrameLayout p1080 = HalfFrameLayout.forPreset(ResolutionPreset.P1080, true);
        assertEquals(1080, p1080.getHalfWidth());
        assertEquals(810, p1080.getHalfHeight());
        assertEquals(28, p1080.getDividerHeight());
        assertEquals(1648, p1080.getOutputHeight());
    }

    @Test
    public void oppositeOrientationHalfIsCenterCroppedFullBleedIntoSlot() {
        HalfFrameLayout portraitSlot = HalfFrameLayout.forPreset(ResolutionPreset.P480, false);
        // A landscape Half 2 (640x480) dropped into a portrait 360x480 slot: crop horizontally.
        assertEquals(new CropMath.CropRect(140, 0, 360, 480),
                portraitSlot.slotCrop(640, 480));
        // A portrait Half 2 (480x640) into that slot: crop vertically.
        assertEquals(new CropMath.CropRect(0, 0, 480, 640).getWidth(),
                portraitSlot.slotCrop(480, 640).getWidth());
        assertEquals(0, portraitSlot.slotCrop(480, 640).getLeft());
        assertEquals(0, portraitSlot.slotCrop(480, 640).getTop());

        HalfFrameLayout landscapeSlot = HalfFrameLayout.forPreset(ResolutionPreset.P480, true);
        // A portrait Half 2 (360x480) into a landscape 480x360 slot: crop vertically.
        assertEquals(new CropMath.CropRect(0, 105, 360, 270),
                landscapeSlot.slotCrop(360, 480));
        // A landscape Half 2 at the slot aspect stays full-bleed.
        assertEquals(new CropMath.CropRect(0, 0, 640, 480),
                landscapeSlot.slotCrop(640, 480));
    }
}
