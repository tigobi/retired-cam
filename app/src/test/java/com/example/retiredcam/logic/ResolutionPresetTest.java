package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import org.junit.Test;

public class ResolutionPresetTest {

    @Test
    public void presetsExposeExpectedLabelsAndDimensions() {
        assertEquals("480P", ResolutionPreset.P480.getLabel());
        assertEquals(640, ResolutionPreset.P480.getLandscapeWidth());
        assertEquals(480, ResolutionPreset.P480.getLandscapeHeight());
        assertEquals(480, ResolutionPreset.P480.getPortraitWidth());
        assertEquals(640, ResolutionPreset.P480.getPortraitHeight());

        assertEquals("720P", ResolutionPreset.P720.getLabel());
        assertEquals(960, ResolutionPreset.P720.getLandscapeWidth());
        assertEquals(720, ResolutionPreset.P720.getLandscapeHeight());
        assertEquals(720, ResolutionPreset.P720.getPortraitWidth());
        assertEquals(960, ResolutionPreset.P720.getPortraitHeight());

        assertEquals("1080P", ResolutionPreset.P1080.getLabel());
        assertEquals(1440, ResolutionPreset.P1080.getLandscapeWidth());
        assertEquals(1080, ResolutionPreset.P1080.getLandscapeHeight());
        assertEquals(1080, ResolutionPreset.P1080.getPortraitWidth());
        assertEquals(1440, ResolutionPreset.P1080.getPortraitHeight());
    }

    @Test
    public void everyPresetKeepsExactFourToThreeRatio() {
        for (ResolutionPreset preset : ResolutionPreset.values()) {
            assertEquals(preset.getLandscapeWidth() * 3, preset.getLandscapeHeight() * 4);
            assertEquals(preset.getPortraitWidth() * 4, preset.getPortraitHeight() * 3);
        }
    }

    @Test
    public void cyclesInOrderAndFallsBackTo720pForUnknownStoredName() {
        assertSame(ResolutionPreset.P720, ResolutionPreset.P480.next());
        assertSame(ResolutionPreset.P1080, ResolutionPreset.P480.next().next());
        assertSame(ResolutionPreset.P1080, ResolutionPreset.P720.next());
        assertSame(ResolutionPreset.P480, ResolutionPreset.P1080.next());

        assertSame(ResolutionPreset.P720, ResolutionPreset.fromStoredName(null));
        assertSame(ResolutionPreset.P720, ResolutionPreset.fromStoredName(""));
        assertSame(ResolutionPreset.P720, ResolutionPreset.fromStoredName("4K"));
        assertSame(ResolutionPreset.P720, ResolutionPreset.fromStoredName("P720"));
        assertSame(ResolutionPreset.P1080, ResolutionPreset.fromStoredName("P1080"));
        assertSame(ResolutionPreset.P480, ResolutionPreset.fromStoredName("P480"));
    }
}
