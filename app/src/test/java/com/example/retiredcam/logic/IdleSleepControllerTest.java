package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class IdleSleepControllerTest {

    @Test
    public void timeoutIsSixtySecondsAndAwakeControllerSchedules() {
        IdleSleepController controller = new IdleSleepController();

        assertEquals(60_000L, IdleSleepController.IDLE_TIMEOUT_MS);
        assertFalse(controller.isAsleep());
        assertTrue(controller.shouldScheduleTimeout());
    }

    @Test
    public void markAsleepAndWakeToggleState() {
        IdleSleepController controller = new IdleSleepController();

        assertTrue(controller.markAsleep());
        assertTrue(controller.isAsleep());
        assertFalse(controller.shouldScheduleTimeout());
        assertFalse("Second sleep transition is ignored while already asleep",
                controller.markAsleep());

        controller.wake();
        assertFalse(controller.isAsleep());
        assertTrue(controller.shouldScheduleTimeout());
    }

    @Test
    public void activeBurstSuppressesSleep() {
        IdleSleepController controller = new IdleSleepController();
        controller.setBurstInProgress(true);

        assertFalse(controller.shouldScheduleTimeout());
        assertFalse(controller.markAsleep());
        assertFalse(controller.isAsleep());

        controller.setBurstInProgress(false);
        assertTrue(controller.shouldScheduleTimeout());
        assertTrue(controller.markAsleep());
    }

    @Test
    public void activeScreenFlashSuppressesSleep() {
        IdleSleepController controller = new IdleSleepController();
        controller.setScreenFlashActive(true);

        assertFalse(controller.shouldScheduleTimeout());
        assertFalse(controller.markAsleep());
        assertFalse(controller.isAsleep());

        controller.setScreenFlashActive(false);
        assertTrue(controller.markAsleep());
    }

    @Test
    public void permissionPanelSuppressesSleep() {
        IdleSleepController controller = new IdleSleepController();
        controller.setPermissionPanelVisible(true);

        assertFalse(controller.shouldScheduleTimeout());
        assertFalse(controller.markAsleep());
        assertFalse(controller.isAsleep());

        controller.setPermissionPanelVisible(false);
        assertTrue(controller.markAsleep());
    }

    @Test
    public void guideDialogSuppressesSleep() {
        IdleSleepController controller = new IdleSleepController();
        controller.setGuideDialogVisible(true);

        assertFalse(controller.shouldScheduleTimeout());
        assertFalse(controller.markAsleep());
        assertFalse(controller.isAsleep());

        controller.setGuideDialogVisible(false);
        assertTrue(controller.markAsleep());
    }

    @Test
    public void wakeClearsAsleepStateEvenWhileBusy() {
        IdleSleepController controller = new IdleSleepController();
        assertTrue(controller.markAsleep());

        controller.setBurstInProgress(true);
        controller.wake();

        assertFalse(controller.isAsleep());
        assertFalse(controller.shouldScheduleTimeout());

        controller.setBurstInProgress(false);
        assertTrue(controller.shouldScheduleTimeout());
    }
}
