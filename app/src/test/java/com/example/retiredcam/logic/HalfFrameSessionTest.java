package com.example.retiredcam.logic;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HalfFrameSessionTest {

    @Test
    public void armConsumeAndClearKeepOnlyOneFirstHalf() {
        HalfFrameSession session = new HalfFrameSession();
        byte[] jpeg = new byte[]{1, 2, 3, 4};

        assertFalse(session.hasFirstHalf());
        assertNull(session.consumeFirstHalf());

        session.armFirstHalf(jpeg, 360, 480, false, FilmStyle.EXP_98);
        assertTrue(session.hasFirstHalf());

        HalfFrameSession.Half consumed = session.consumeFirstHalf();
        assertArrayEquals(jpeg, consumed.getJpegBytes());
        assertTrue(consumed.getWidth() == 360);
        assertTrue(consumed.getHeight() == 480);
        assertFalse(consumed.isLandscape());
        assertTrue(consumed.getStyle() == FilmStyle.EXP_98);
        assertFalse(session.hasFirstHalf());
        assertNull(session.consumeFirstHalf());
    }

    @Test
    public void clearDropsArmedHalfAndLandscapeFlagIsStored() {
        HalfFrameSession session = new HalfFrameSession();
        session.armFirstHalf(new byte[]{9}, 480, 360, true, FilmStyle.HOLGA_2X);
        session.clear();

        assertFalse(session.hasFirstHalf());
        assertNull(session.consumeFirstHalf());
    }

    @Test
    public void rejectsInvalidArmArguments() {
        HalfFrameSession session = new HalfFrameSession();
        assertThrows(NullPointerException.class,
                () -> session.armFirstHalf(null, 360, 480, false, FilmStyle.EXP_98));
        assertThrows(IllegalArgumentException.class,
                () -> session.armFirstHalf(new byte[0], 360, 480, false, FilmStyle.EXP_98));
        assertThrows(IllegalArgumentException.class,
                () -> session.armFirstHalf(new byte[]{1}, 0, 480, false, FilmStyle.EXP_98));
        assertThrows(NullPointerException.class,
                () -> session.armFirstHalf(new byte[]{1}, 360, 480, false, null));
    }
}
