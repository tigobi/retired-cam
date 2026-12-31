package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

public class CameraAspectRatioTest {

    @Test
    public void fourByThreeUsesFullThreeByFourPreview() {
        assertEquals(new CropMath.CropRect(0, 0, 480, 640),
                CameraAspectRatio.RATIO_4_3.centerCrop(480, 640));
        assertEquals(new CropMath.CropRect(0, 0, 640, 480),
                CameraAspectRatio.RATIO_4_3.centerCrop(640, 480));
    }

    @Test
    public void threeByTwoUsesCenteredPortraitAndLandscapeCrops() {
        assertEquals(new CropMath.CropRect(27, 0, 426, 640),
                CameraAspectRatio.RATIO_3_2.centerCrop(480, 640));
        assertEquals(new CropMath.CropRect(0, 27, 640, 426),
                CameraAspectRatio.RATIO_3_2.centerCrop(640, 480));
    }

    @Test
    public void squareUsesCenteredPortraitAndLandscapeCrops() {
        assertEquals(new CropMath.CropRect(0, 80, 480, 480),
                CameraAspectRatio.RATIO_1_1.centerCrop(480, 640));
        assertEquals(new CropMath.CropRect(80, 0, 480, 480),
                CameraAspectRatio.RATIO_1_1.centerCrop(640, 480));
    }

    @Test
    public void selectableRatiosCycleFourThreeThreeTwoSquareAndHalfFrame() {
        assertEquals(CameraAspectRatio.RATIO_3_2, CameraAspectRatio.RATIO_4_3.next());
        assertEquals(CameraAspectRatio.RATIO_1_1, CameraAspectRatio.RATIO_3_2.next());
        assertEquals(CameraAspectRatio.HALF_FRAME, CameraAspectRatio.RATIO_1_1.next());
        assertEquals(CameraAspectRatio.RATIO_4_3, CameraAspectRatio.HALF_FRAME.next());
        assertEquals(4, CameraAspectRatio.values().length);
        assertEquals("4:3", CameraAspectRatio.RATIO_4_3.getLabel());
        assertEquals("3:2", CameraAspectRatio.RATIO_3_2.getLabel());
        assertEquals("1:1", CameraAspectRatio.RATIO_1_1.getLabel());
        assertEquals("½", CameraAspectRatio.HALF_FRAME.getLabel());
        assertEquals(CameraAspectRatio.HALF_FRAME,
                CameraAspectRatio.fromStoredName(CameraAspectRatio.HALF_FRAME.name()));
        assertEquals(CameraAspectRatio.RATIO_3_2,
                CameraAspectRatio.fromStoredName(CameraAspectRatio.RATIO_3_2.name()));
        assertEquals(CameraAspectRatio.RATIO_4_3, CameraAspectRatio.fromStoredName("RATIO_16_9"));
        assertEquals(CameraAspectRatio.RATIO_4_3, CameraAspectRatio.fromStoredName(null));
        assertEquals(new CropMath.CropRect(0, 0, 480, 640),
                CameraAspectRatio.HALF_FRAME.centerCrop(480, 640));
    }

    @Test
    public void targetDimensionsPreserveOrientationAndRatio() {
        assertEquals(new CropMath.Dimensions(640, 480),
                CameraAspectRatio.RATIO_4_3.targetDimensions(true, ResolutionPreset.P480));
        assertEquals(new CropMath.Dimensions(426, 640),
                CameraAspectRatio.RATIO_3_2.targetDimensions(false, ResolutionPreset.P480));
        assertEquals(new CropMath.Dimensions(640, 640),
                CameraAspectRatio.RATIO_1_1.targetDimensions(true, ResolutionPreset.P480));
        assertEquals(new CropMath.Dimensions(960, 640),
                CameraAspectRatio.RATIO_3_2.targetDimensions(true, ResolutionPreset.P720));
        assertEquals(new CropMath.Dimensions(1440, 1440),
                CameraAspectRatio.RATIO_1_1.targetDimensions(true, ResolutionPreset.P1080));
    }

    @Test
    public void rejectsInvalidDimensions() {
        assertThrows(IllegalArgumentException.class,
                () -> CameraAspectRatio.RATIO_3_2.centerCrop(0, 640));
        assertThrows(IllegalArgumentException.class,
                () -> CameraAspectRatio.RATIO_1_1.centerCrop(640, -1));
    }
}
