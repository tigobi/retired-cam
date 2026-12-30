package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import org.junit.Test;

public class CollageThemeTest {

    @Test
    public void darkPaletteMatchesExactSpecification() {
        assertTheme(CollageTheme.DARK,
                0xFF0E0E0E, 0xFF151518, 0xFF2A2A30,
                0xFFECE6D8, 0xFF8A8A92, 0xFF242429);
    }

    @Test
    public void paperPaletteMatchesExactSpecification() {
        assertTheme(CollageTheme.PAPER,
                0xFFF2EFE9, 0xFFE9E5DD, 0xFFCFCAC0,
                0xFF18181B, 0xFF6E6A63, 0xFFDCD7CE);
    }

    @Test
    public void storedThemeParsingDefaultsToDark() {
        assertSame(CollageTheme.DARK, CollageTheme.fromStoredName(null));
        assertSame(CollageTheme.DARK, CollageTheme.fromStoredName(""));
        assertSame(CollageTheme.DARK, CollageTheme.fromStoredName("unknown"));
        assertSame(CollageTheme.DARK, CollageTheme.fromStoredName("dark"));
        assertSame(CollageTheme.PAPER, CollageTheme.fromStoredName("PAPER"));
    }

    private static void assertTheme(CollageTheme theme, int canvas, int cell, int border,
                                    int primary, int secondary, int divider) {
        assertEquals(canvas, theme.getCanvasBackground());
        assertEquals(cell, theme.getCellBackdrop());
        assertEquals(border, theme.getImageBorder());
        assertEquals(primary, theme.getPrimaryCaption());
        assertEquals(secondary, theme.getSecondaryCaption());
        assertEquals(divider, theme.getFooterDivider());
    }
}
