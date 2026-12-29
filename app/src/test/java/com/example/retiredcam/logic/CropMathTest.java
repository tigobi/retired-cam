package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CropMathTest {

    @Test
    public void targetDimensionsChoosePortrait480x640OrLandscape640x480() {
        assertEquals(new CropMath.Dimensions(480, 640), CropMath.targetDimensions(300, 400));
        assertEquals(new CropMath.Dimensions(480, 640), CropMath.targetDimensions(1080, 1920));
        assertEquals(new CropMath.Dimensions(640, 480), CropMath.targetDimensions(400, 300));
        assertEquals(new CropMath.Dimensions(640, 480), CropMath.targetDimensions(1920, 1080));
        // Square is treated as landscape for a deterministic 4:3 result.
        assertEquals(new CropMath.Dimensions(640, 480), CropMath.targetDimensions(500, 500));
        assertTrue(CropMath.isPortrait(300, 400));
        assertFalse(CropMath.isPortrait(400, 300));
        assertFalse(CropMath.isPortrait(400, 400));
    }

    @Test
    public void targetDimensionsFollowSelectedResolutionPresetAndOrientation() {
        assertEquals(new CropMath.Dimensions(720, 960),
                CropMath.targetDimensions(300, 400, ResolutionPreset.P720));
        assertEquals(new CropMath.Dimensions(960, 720),
                CropMath.targetDimensions(400, 300, ResolutionPreset.P720));
        assertEquals(new CropMath.Dimensions(1080, 1440),
                CropMath.targetDimensions(1080, 1920, ResolutionPreset.P1080));
        assertEquals(new CropMath.Dimensions(1440, 1080),
                CropMath.targetDimensions(1920, 1080, ResolutionPreset.P1080));
        assertEquals(new CropMath.Dimensions(480, 640),
                CropMath.targetDimensions(300, 400, ResolutionPreset.P480));
        assertThrows(IllegalArgumentException.class,
                () -> CropMath.targetDimensions(400, 300, null));
        assertThrows(IllegalArgumentException.class,
                () -> CropMath.targetDimensions(0, 300, ResolutionPreset.P720));
    }

    @Test
    public void portraitTooTallTrimsTopAndBottom() {
        CropMath.CropRect crop = CropMath.centerCrop(480, 800);
        assertEquals(new CropMath.CropRect(0, 80, 480, 640), crop);
        assertEquals(0, crop.getLeft());
        assertEquals(80, crop.getTop());
        assertEquals(480, crop.getRight());
        assertEquals(720, crop.getBottom());
    }

    @Test
    public void portraitTooWideTrimsSides() {
        CropMath.CropRect crop = CropMath.centerCrop(480, 600);
        assertEquals(new CropMath.CropRect(15, 0, 450, 600), crop);
    }

    @Test
    public void landscapeTooWideTrimsSides() {
        CropMath.CropRect crop = CropMath.centerCrop(800, 480);
        assertEquals(new CropMath.CropRect(80, 0, 640, 480), crop);
    }

    @Test
    public void landscapeTooTallTrimsTopAndBottom() {
        CropMath.CropRect crop = CropMath.centerCrop(600, 480);
        assertEquals(new CropMath.CropRect(0, 15, 600, 450), crop);
        CropMath.CropRect square = CropMath.centerCrop(800, 800);
        assertEquals(new CropMath.CropRect(0, 100, 800, 600), square);
    }

    @Test
    public void exactAspectRatiosAreUnchanged() {
        assertEquals(new CropMath.CropRect(0, 0, 640, 480), CropMath.centerCrop(640, 480));
        assertEquals(new CropMath.CropRect(0, 0, 480, 640), CropMath.centerCrop(480, 640));
        assertEquals(new CropMath.CropRect(0, 0, 1920, 1440), CropMath.centerCrop(1920, 1440));
    }

    @Test
    public void oddDimensionsStayInBoundsAndCentered() {
        int[][] inputs = {{401, 1000}, {777, 555}, {3, 1}, {1, 1000}, {1000, 1}, {640, 481}};
        for (int[] size : inputs) {
            CropMath.CropRect crop = CropMath.centerCrop(size[0], size[1]);
            assertTrue(crop.getWidth() >= 1);
            assertTrue(crop.getHeight() >= 1);
            assertTrue(crop.getLeft() >= 0);
            assertTrue(crop.getTop() >= 0);
            assertTrue(crop.getRight() <= size[0]);
            assertTrue(crop.getBottom() <= size[1]);
            assertTrue(Math.abs((size[0] - crop.getWidth()) - 2 * crop.getLeft()) <= 1);
            assertTrue(Math.abs((size[1] - crop.getHeight()) - 2 * crop.getTop()) <= 1);
        }

        CropMath.CropRect oddPortrait = CropMath.centerCrop(403, 1000);
        assertEquals(403, oddPortrait.getWidth());
        assertEquals(537, oddPortrait.getHeight());
        assertEquals(0, oddPortrait.getLeft());
        assertEquals(231, oddPortrait.getTop());
    }

    @Test
    public void invalidDimensionsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> CropMath.centerCrop(0, 100));
        assertThrows(IllegalArgumentException.class, () -> CropMath.centerCrop(100, 0));
        assertThrows(IllegalArgumentException.class, () -> CropMath.centerCrop(-1, 100));
        assertThrows(IllegalArgumentException.class, () -> CropMath.centerCrop(100, -1));
        assertThrows(IllegalArgumentException.class, () -> CropMath.targetDimensions(0, 0));
        assertThrows(IllegalArgumentException.class, () -> CropMath.isPortrait(-5, 5));
    }
}
