package com.example.retiredcam.camera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.example.retiredcam.logic.ResolutionPreset;

import org.junit.Test;

public class FilmProcessorBloomCapTest {

    @Test
    public void bloomWorkingBitmapsStayWithinFixed140And56PixelCaps() {
        for (ResolutionPreset preset : ResolutionPreset.values()) {
            int[][] orientations = {
                    {preset.getLandscapeWidth(), preset.getLandscapeHeight()},
                    {preset.getPortraitWidth(), preset.getPortraitHeight()},
                    {preset.getLandscapeWidth(), preset.getLandscapeWidth()},
                    {preset.getPortraitWidth(), preset.getPortraitWidth() * 9 / 16}
            };
            for (int[] size : orientations) {
                int[] pass1 = FilmProcessor.fitWithinMaxDimension(size[0], size[1], 140);
                int[] pass2 = FilmProcessor.fitWithinMaxDimension(size[0], size[1], 56);
                assertTrue(pass1[0] > 0 && pass1[1] > 0);
                assertTrue(pass2[0] > 0 && pass2[1] > 0);
                assertTrue(Math.max(pass1[0], pass1[1]) <= 140);
                assertTrue(Math.max(pass2[0], pass2[1]) <= 56);
                assertEquals("Pass 1 longest edge hits cap",
                        140, Math.max(pass1[0], pass1[1]));
                assertEquals("Pass 2 longest edge hits cap",
                        56, Math.max(pass2[0], pass2[1]));
            }
        }
    }

    @Test
    public void bloomCapDoesNotUpscaleSmallInputs() {
        int[] small = FilmProcessor.fitWithinMaxDimension(96, 72, 140);
        assertEquals(96, small[0]);
        assertEquals(72, small[1]);
        int[] tiny = FilmProcessor.fitWithinMaxDimension(32, 24, 56);
        assertEquals(32, tiny[0]);
        assertEquals(24, tiny[1]);
    }
}
