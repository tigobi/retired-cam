package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class DoubleExposureBlendTest {

    @Test
    public void staticHighlightKeepsColorHeadroomInsteadOfClipping() {
        float blended = DoubleExposureBlend.blendChannel(0.85f, 0.85f);
        assertTrue("Static 0.85 highlights must stay below 0.86 but got " + blended,
                blended < 0.86f);
        assertEquals(0.821916f, blended, 0.0005f);
    }

    @Test
    public void staticMidtonesStayLuminous() {
        float blended = DoubleExposureBlend.blendChannel(0.50f, 0.50f);
        assertEquals(0.5644f, blended, 0.0005f);
        assertTrue(blended > 0.55f && blended < 0.58f);
    }

    @Test
    public void movedSubjectRemainsVisibleAsGhost() {
        float blended = DoubleExposureBlend.blendChannel(0.90f, 0.10f);
        assertTrue("Moved 0.90/0.10 subject must remain visible: " + blended,
                blended > 0.60f);
        assertEquals(0.638384f, blended, 0.0005f);
        assertEquals(DoubleExposureBlend.blendChannel(0.10f, 0.90f), blended, 0.000001f);
    }
}
