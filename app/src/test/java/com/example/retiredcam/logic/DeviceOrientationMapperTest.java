package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class DeviceOrientationMapperTest {

    @Test
    public void startsInPortraitAndIgnoresUnknown() {
        DeviceOrientationMapper mapper = new DeviceOrientationMapper();
        assertEquals(DeviceOrientationMapper.PORTRAIT, mapper.getSnappedAngle());
        assertEquals(0, mapper.onOrientationChanged(-1));
        assertEquals(0, mapper.onOrientationChanged(0));
        assertEquals(0, mapper.onOrientationChanged(24));
        assertEquals(0, mapper.onOrientationChanged(336));
    }

    @Test
    public void switchesIntoLandscapeRightOnlyPast65AndReturnsOnlyWithin25() {
        DeviceOrientationMapper mapper = new DeviceOrientationMapper();
        assertEquals(0, mapper.onOrientationChanged(64));
        assertEquals(90, mapper.onOrientationChanged(65));
        assertEquals(90, mapper.onOrientationChanged(90));
        assertEquals(90, mapper.onOrientationChanged(120));
        // Hysteresis: tilting back toward portrait still stays landscape.
        assertEquals(90, mapper.onOrientationChanged(60));
        assertEquals(90, mapper.onOrientationChanged(40));
        assertEquals(90, mapper.onOrientationChanged(26));
        assertEquals(0, mapper.onOrientationChanged(25));
        assertEquals(0, mapper.onOrientationChanged(0));
    }

    @Test
    public void switchesIntoLandscapeLeftOnlyPast65AndReturnsOnlyWithin25() {
        DeviceOrientationMapper mapper = new DeviceOrientationMapper();
        assertEquals(0, mapper.onOrientationChanged(296));
        assertEquals(270, mapper.onOrientationChanged(295));
        assertEquals(270, mapper.onOrientationChanged(270));
        assertEquals(270, mapper.onOrientationChanged(230));
        // Hysteresis while tilted back.
        assertEquals(270, mapper.onOrientationChanged(310));
        assertEquals(270, mapper.onOrientationChanged(334));
        assertEquals(0, mapper.onOrientationChanged(335));
        assertEquals(0, mapper.onOrientationChanged(350));
    }

    @Test
    public void upsideDownSectorIsIgnoredFromEveryState() {
        DeviceOrientationMapper mapper = new DeviceOrientationMapper();
        for (int angle : new int[]{155, 170, 180, 190, 205}) {
            assertEquals(0, mapper.onOrientationChanged(angle));
        }
        assertEquals(90, mapper.onOrientationChanged(90));
        for (int angle : new int[]{155, 180, 205}) {
            assertEquals(90, mapper.onOrientationChanged(angle));
        }
        assertEquals(0, mapper.onOrientationChanged(0));
        assertEquals(270, mapper.onOrientationChanged(270));
        for (int angle : new int[]{155, 180, 205}) {
            assertEquals(270, mapper.onOrientationChanged(angle));
        }
    }

    @Test
    public void fullRotationSequenceVisitsAllThreeSnappedAngles() {
        DeviceOrientationMapper mapper = new DeviceOrientationMapper();
        int[] raw = {0, 30, 65, 90, 120, 180, 240, 270, 295, 330, 335, 359};
        int[] expected = {0, 0, 90, 90, 90, 90, 270, 270, 270, 270, 0, 0};
        for (int i = 0; i < raw.length; i++) {
            assertEquals("raw=" + raw[i], expected[i], mapper.onOrientationChanged(raw[i]));
        }
    }

    @Test
    public void mapsSnappedAnglesToSurfaceAndUiRotationTable() {
        assertEquals(DeviceOrientationMapper.SURFACE_ROTATION_0,
                DeviceOrientationMapper.surfaceRotationForSnappedAngle(0));
        assertEquals(DeviceOrientationMapper.SURFACE_ROTATION_90,
                DeviceOrientationMapper.surfaceRotationForSnappedAngle(270));
        assertEquals(DeviceOrientationMapper.SURFACE_ROTATION_270,
                DeviceOrientationMapper.surfaceRotationForSnappedAngle(90));

        assertEquals(0f, DeviceOrientationMapper.uiRotationForSnappedAngle(0), 0f);
        assertEquals(90f, DeviceOrientationMapper.uiRotationForSnappedAngle(270), 0f);
        assertEquals(-90f, DeviceOrientationMapper.uiRotationForSnappedAngle(90), 0f);
    }
}
