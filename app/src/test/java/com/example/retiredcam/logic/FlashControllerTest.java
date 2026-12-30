package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FlashControllerTest {
    @Test
    public void rearHardwareFlashTogglesOffAndOn() {
        FlashController controller = new FlashController();

        assertTrue(controller.isFlashSupported(false, true));
        assertEquals(FlashController.MODE_OFF, controller.resolveFlashMode(false, true));

        assertTrue(controller.cycleFlash(false, true));
        assertTrue(controller.isRearHardwareFlashOn());
        assertEquals(FlashController.MODE_ON, controller.resolveFlashMode(false, true));

        assertFalse(controller.cycleFlash(false, true));
        assertFalse(controller.isRearHardwareFlashOn());
        assertEquals(FlashController.MODE_OFF, controller.resolveFlashMode(false, true));
    }

    @Test
    public void rearWithoutHardwareFlashStaysDisabled() {
        FlashController controller = new FlashController();

        assertFalse(controller.isFlashSupported(false, false));
        assertFalse(controller.cycleFlash(false, false));
        assertEquals(FlashController.MODE_OFF, controller.resolveFlashMode(false, false));
    }

    @Test
    public void frontCameraUsesScreenFlashIndependentOfHardware() {
        FlashController controller = new FlashController();

        assertTrue(controller.isFlashSupported(true, false));
        assertEquals(FlashController.MODE_OFF, controller.resolveFlashMode(true, false));

        assertTrue(controller.cycleFlash(true, false));
        assertTrue(controller.isFrontScreenFlashEnabled());
        assertFalse(controller.isRearHardwareFlashOn());
        assertEquals(FlashController.MODE_SCREEN, controller.resolveFlashMode(true, false));

        assertFalse(controller.cycleFlash(true, false));
        assertEquals(FlashController.MODE_OFF, controller.resolveFlashMode(true, false));
    }

    @Test
    public void rearAndFrontFlashStatesRemainIndependent() {
        FlashController controller = new FlashController();
        controller.cycleFlash(false, true);
        controller.cycleFlash(true, false);

        assertTrue(controller.isRearHardwareFlashOn());
        assertTrue(controller.isFrontScreenFlashEnabled());
        assertEquals(FlashController.MODE_ON, controller.resolveFlashMode(false, true));
        assertEquals(FlashController.MODE_SCREEN, controller.resolveFlashMode(true, false));

        controller.cycleFlash(true, false);
        assertTrue(controller.isRearHardwareFlashOn());
        assertEquals(FlashController.MODE_OFF, controller.resolveFlashMode(true, false));
    }

    @Test
    public void brightnessTransitionsPreserveOriginalValue() {
        FlashController controller = new FlashController();
        float original = 0.35f;

        assertEquals(FlashController.BRIGHTNESS_FRAMING,
                controller.startFramingBrightness(original), 0.001f);
        assertTrue(controller.hasSavedWindowBrightness());

        assertEquals(FlashController.BRIGHTNESS_PULSE,
                controller.startPulseBrightness(FlashController.BRIGHTNESS_FRAMING), 0.001f);
        assertEquals(FlashController.BRIGHTNESS_FRAMING,
                controller.clearPulseBrightness(true), 0.001f);
        assertEquals(original, controller.restoreBrightness(), 0.001f);
        assertFalse(controller.hasSavedWindowBrightness());
    }

    @Test
    public void brightnessRestoresOriginalWhenFlashOrFrontLensStops() {
        FlashController controller = new FlashController();
        float original = FlashController.BRIGHTNESS_NONE;

        assertEquals(FlashController.BRIGHTNESS_FRAMING,
                controller.startFramingBrightness(original), 0.001f);
        assertEquals(FlashController.BRIGHTNESS_PULSE,
                controller.startPulseBrightness(FlashController.BRIGHTNESS_FRAMING), 0.001f);
        assertEquals(original, controller.clearPulseBrightness(false), 0.001f);
        assertFalse(controller.hasSavedWindowBrightness());

        assertEquals(FlashController.BRIGHTNESS_FRAMING,
                controller.startFramingBrightness(0.2f), 0.001f);
        assertEquals(0.2f, controller.restoreBrightness(), 0.001f);
    }
}
