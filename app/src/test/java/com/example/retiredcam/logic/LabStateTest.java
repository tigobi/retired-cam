package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LabStateTest {

    @Test
    public void defaultsMatchLabSpec() {
        LabState state = new LabState();
        assertEquals(FilmStyle.EXP_98, state.getStyle());
        assertEquals(LabAspectRatio.ORIGINAL, state.getAspectRatio());
        assertEquals(ResolutionPreset.P1080, state.getResolutionPreset());
        assertTrue(state.isStampEnabled());
        assertTrue(state.isStampRelevant());
        assertFalse(state.hasSecondPhotoUri());
        assertFalse(state.isSecondPhotoRelevant());
    }

    @Test
    public void styleSwitchingControlsStampAndSecondPhotoVisibility() {
        LabState state = new LabState();
        for (FilmStyle style : FilmStyle.values()) {
            boolean expectedStamp = style == FilmStyle.EXP_98 || style == FilmStyle.CCD_2005;
            assertEquals(style + " stamp support", expectedStamp,
                    LabState.supportsStamp(style));
        }
        assertTrue(state.isStampRelevant());
        assertFalse(state.isSecondPhotoRelevant());

        state.setStyle(FilmStyle.HELIOS_44);
        assertFalse(state.isStampRelevant());
        assertFalse(state.isSecondPhotoRelevant());
        state.setStyle(FilmStyle.CCD_2005);
        assertTrue(state.isStampRelevant());
        assertFalse(state.isSecondPhotoRelevant());

        state.setStyle(FilmStyle.HOLGA_2X);
        assertFalse(state.isStampRelevant());
        assertTrue(state.isSecondPhotoRelevant());
    }

    @Test
    public void stampToggleAndOptionalSecondPhotoStatePersistUntilChanged() {
        LabState state = new LabState();
        state.setStampEnabled(false);
        assertFalse(state.isStampEnabled());
        state.setStampEnabled(true);
        assertTrue(state.isStampEnabled());

        state.setStyle(FilmStyle.HOLGA_2X);
        state.setSecondPhotoUri("content://photos/2");
        assertTrue(state.hasSecondPhotoUri());
        assertEquals("content://photos/2", state.getSecondPhotoUri());
        state.setSecondPhotoUri("   ");
        assertFalse(state.hasSecondPhotoUri());
        assertNull(state.getSecondPhotoUri());

        state.setSecondPhotoUri("content://photos/3");
        state.clearSecondPhotoUri();
        assertFalse(state.hasSecondPhotoUri());
    }

    @Test
    public void aspectAndResolutionCanBeChangedIndependently() {
        LabState state = new LabState();
        state.setAspectRatio(LabAspectRatio.RATIO_3_2);
        state.setResolutionPreset(ResolutionPreset.P720);
        assertEquals(LabAspectRatio.RATIO_3_2, state.getAspectRatio());
        assertEquals(ResolutionPreset.P720, state.getResolutionPreset());
        assertEquals(CameraAspectRatio.RATIO_3_2, state.getAspectRatio().getCameraAspectRatio());
        assertEquals(null, LabAspectRatio.ORIGINAL.getCameraAspectRatio());
        assertEquals(ResolutionPreset.P1080, state.cycleResolutionPreset());
        assertEquals("ОРИГ", LabAspectRatio.ORIGINAL.getLabel(true));
        assertEquals("ORIG", LabAspectRatio.ORIGINAL.getLabel(false));
    }
}
