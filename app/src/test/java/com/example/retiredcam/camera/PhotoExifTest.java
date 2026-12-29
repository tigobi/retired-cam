package com.example.retiredcam.camera;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class PhotoExifTest {

    @Test
    public void mapsEveryStoredStyleTagToItsDisplayLabel() {
        assertEquals("CCD 2005", PhotoExif.styleLabelForTag("CCD_2005"));
        assertEquals("WARM GOLD", PhotoExif.styleLabelForTag("WARM_FILM"));
        assertEquals("CINE NIGHT", PhotoExif.styleLabelForTag("COLD_NIGHT"));
        assertEquals("HARD B&W", PhotoExif.styleLabelForTag("HARD_BW"));
        assertEquals("LOMO CROSS", PhotoExif.styleLabelForTag("LOMO_CROSS"));
        assertEquals("DEFECT: DOUBLE EXP", PhotoExif.styleLabelForTag("DOUBLE_EXPOSURE"));
    }

    @Test
    public void handlesMissingWhitespaceNullsAndUnknownCommentsSafely() {
        assertEquals(PhotoExif.UNKNOWN_STYLE, PhotoExif.styleLabelForTag(null));
        assertEquals(PhotoExif.UNKNOWN_STYLE, PhotoExif.styleLabelForTag("   "));
        assertEquals(PhotoExif.UNKNOWN_STYLE, PhotoExif.styleLabelForTag("\u0000"));
        assertEquals("CCD 2005", PhotoExif.styleLabelForTag(" CCD_2005 \u0000"));
        assertEquals("CONTACT_SHEET", PhotoExif.styleLabelForTag("contact_sheet"));
    }
}
