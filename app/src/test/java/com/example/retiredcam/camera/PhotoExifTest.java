package com.example.retiredcam.camera;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class PhotoExifTest {

    @Test
    public void normalizesStoredStyleTagsWithoutChangingEnumNames() {
        assertEquals("CCD_2005", PhotoExif.normalizeStyleTag("CCD_2005"));
        assertEquals("WARM_FILM", PhotoExif.normalizeStyleTag(" WARM_FILM "));
        assertEquals("COLD_NIGHT", PhotoExif.normalizeStyleTag("COLD_NIGHT\u0000"));
        assertEquals("HARD_BW", PhotoExif.normalizeStyleTag("\u0000HARD_BW\u0000"));
        assertEquals("LOMO_CROSS", PhotoExif.normalizeStyleTag("LOMO_CROSS"));
        assertEquals("DOUBLE_EXPOSURE", PhotoExif.normalizeStyleTag("DOUBLE_EXPOSURE"));
    }

    @Test
    public void handlesMissingPaddingAndCustomTagsSafely() {
        assertEquals("", PhotoExif.normalizeStyleTag(null));
        assertEquals("", PhotoExif.normalizeStyleTag("   "));
        assertEquals("", PhotoExif.normalizeStyleTag("\u0000"));
        assertEquals("CONTACT_SHEET", PhotoExif.normalizeStyleTag(" CONTACT_SHEET \u0000"));
    }
}
