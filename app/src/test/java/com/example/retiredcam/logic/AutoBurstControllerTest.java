package com.example.retiredcam.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AutoBurstControllerTest {

    @Test
    public void burstProgressesFromFirstToSecondAndFinishes() {
        AutoBurstController controller = new AutoBurstController();
        assertEquals(650L, AutoBurstController.BURST_DELAY_MS);
        assertFalse(controller.isBurstInProgress());

        int session = controller.beginBurst();
        assertTrue(session > 0);
        assertTrue(controller.isBurstInProgress());
        assertTrue(controller.isActive(session));
        assertTrue(controller.isWaitingForFirst(session));
        assertFalse(controller.isWaitingForSecond(session));
        assertFalse("Second shot cannot finish before Shot 1", controller.finishBurst(session));

        assertTrue(controller.onFirstFrameCaptured(session));
        assertTrue(controller.isWaitingForSecond(session));
        assertFalse(controller.isWaitingForFirst(session));
        assertFalse("Duplicate Shot 1 handoff is ignored", controller.onFirstFrameCaptured(session));

        assertTrue(controller.finishBurst(session));
        assertFalse(controller.isBurstInProgress());
        assertFalse(controller.isActive(session));
    }

    @Test
    public void secondBurstCannotStartWhileOneIsPending() {
        AutoBurstController controller = new AutoBurstController();
        int first = controller.beginBurst();
        assertEquals(-1, controller.beginBurst());
        assertTrue(controller.isActive(first));
    }

    @Test
    public void cancelInvalidatesPendingShotOneAndShotTwoCallbacks() {
        AutoBurstController controller = new AutoBurstController();
        int session = controller.beginBurst();
        assertTrue(controller.onFirstFrameCaptured(session));

        int nextGeneration = controller.cancel();
        assertTrue(nextGeneration > session);
        assertFalse(controller.isBurstInProgress());
        assertFalse(controller.isActive(session));
        assertFalse(controller.isWaitingForSecond(session));
        assertFalse(controller.finishBurst(session));

        int nextSession = controller.beginBurst();
        assertTrue(nextSession > nextGeneration);
        assertTrue(controller.isWaitingForFirst(nextSession));
        assertFalse(controller.onFirstFrameCaptured(session));
    }

    @Test
    public void finishRequiresSecondPhaseAndMatchingSession() {
        AutoBurstController controller = new AutoBurstController();
        int first = controller.beginBurst();
        assertTrue(controller.onFirstFrameCaptured(first));
        assertFalse(controller.finishBurst(first + 1));
        assertTrue(controller.isWaitingForSecond(first));
        assertTrue(controller.finishBurst(first));
        assertFalse(controller.finishBurst(first));
    }
}
