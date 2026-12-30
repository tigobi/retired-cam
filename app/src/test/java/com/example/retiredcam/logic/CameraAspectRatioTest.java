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
    public void sixteenByNineBecomesNineBySixteenInPortrait() {
        assertEquals(new CropMath.CropRect(60, 0, 360, 640),
                CameraAspectRatio.RATIO_16_9.centerCrop(480, 640));
        assertEquals(new CropMath.CropRect(0, 60, 640, 360),
                CameraAspectRatio.RATIO_16_9.centerCrop(640, 480));
    }

    @Test
    public void targetDimensionsPreserveOrientationAndRatio() {
        assertEquals(new CropMath.Dimensions(640, 480),
                CameraAspectRatio.RATIO_4_3.targetDimensions(true, ResolutionPreset.P480));
        assertEquals(new CropMath.Dimensions(426, 640),
                CameraAspectRatio.RATIO_3_2.targetDimensions(false, ResolutionPreset.P480));
        assertEquals(new CropMath.Dimensions(640, 640),
                CameraAspectRatio.RATIO_1_1.targetDimensions(true, ResolutionPreset.P480));
        assertEquals(new CropMath.Dimensions(360, 640),
                CameraAspectRatio.RATIO_16_9.targetDimensions(false, ResolutionPreset.P480));
        assertEquals(new CropMath.Dimensions(960, 540),
                CameraAspectRatio.RATIO_16_9.targetDimensions(true, ResolutionPreset.P720));
        assertEquals(new CropMath.Dimensions(1440, 1440),
                CameraAspectRatio.RATIO_1_1.targetDimensions(true, ResolutionPreset.P1080));
    }

    @Test
    public void rejectsInvalidDimensions() {
        assertThrows(IllegalArgumentException.class,
                () -> CameraAspectRatio.RATIO_16_9.centerCrop(0, 640));
        assertThrows(IllegalArgumentException.class,
                () -> CameraAspectRatio.RATIO_3_2.centerCrop(640, -1));
    }
}
