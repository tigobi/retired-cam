package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

public class CartridgeAppearanceTest {

    @Test
    public void everyStyleHasUniqueNonZeroLiveAndDimmerSpentRimColors() {
        Set<Integer> liveColors = new HashSet<>();
        for (FilmStyle style : FilmStyle.values()) {
            int live = CartridgeAppearance.liveRimColor(style);
            int spent = CartridgeAppearance.spentRimColor(style);

            assertTrue(style + " live rim must be opaque", (live >>> 24) == 0xFF);
            assertTrue(style + " spent rim must be opaque", (spent >>> 24) == 0xFF);
            assertNotEquals(style + " spent rim must differ from live", live, spent);
            assertTrue(style + " spent rim must be dimmer", luminance(spent) < luminance(live));
            assertTrue(style + " live rim must be unique", liveColors.add(live));
        }
        assertEquals(FilmStyle.values().length, liveColors.size());
    }

    @Test
    public void heliosUsesAgedCopperWithNeutralSingleRim() {
        assertEquals(0xFFC47B48, CartridgeAppearance.liveRimColor(FilmStyle.HELIOS_44));
        assertEquals(0xFF4E3422, CartridgeAppearance.spentRimColor(FilmStyle.HELIOS_44));
        assertFalse(CartridgeAppearance.hasDoubleRing(FilmStyle.HELIOS_44));
        assertEquals(0, CartridgeAppearance.primerAccentColor(FilmStyle.HELIOS_44));
        assertEquals(0, CartridgeAppearance.spentPrimerAccentColor(FilmStyle.HELIOS_44));
    }

    @Test
    public void onlyHolgaHasDoubleConcentricRing() {
        for (FilmStyle style : FilmStyle.values()) {
            assertEquals(style == FilmStyle.HOLGA_2X, CartridgeAppearance.hasDoubleRing(style));
        }
    }

    @Test
    public void onlyCineHasCrimsonPrimerAccent() {
        for (FilmStyle style : FilmStyle.values()) {
            if (style == FilmStyle.CINE_800T) {
                assertEquals(0xFFD93829, CartridgeAppearance.primerAccentColor(style));
                assertEquals(0xFF5A2420, CartridgeAppearance.spentPrimerAccentColor(style));
            } else {
                assertEquals(0, CartridgeAppearance.primerAccentColor(style));
                assertEquals(0, CartridgeAppearance.spentPrimerAccentColor(style));
            }
        }
        assertFalse(CartridgeAppearance.hasDoubleRing(null));
    }

    private static int luminance(int color) {
        int red = (color >> 16) & 0xFF;
        int green = (color >> 8) & 0xFF;
        int blue = color & 0xFF;
        return red * 299 + green * 587 + blue * 114;
    }
}
