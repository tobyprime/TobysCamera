package dev.tobyscamera.fabric.viewfinder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CaptureServiceTest {
    @Test
    void waitsOneFullFrameBeforeCaptureBecomesReady() {
        CaptureService service = new CaptureService();
        service.requestAfterNextFrame(2);

        assertFalse(service.tick());
        assertTrue(service.tick());
        assertEquals(2, service.takeGridSize());
        assertFalse(service.tick());
    }

    @Test
    void doesNotExposeTheCaptureGridSizeBeforeTheDelayedFrame() {
        CaptureService service = new CaptureService();
        service.requestAfterNextFrame(2);

        assertFalse(service.captureReady());
        service.tick();
        assertFalse(service.captureReady());
        service.tick();
        assertTrue(service.captureReady());
    }

    @Test
    void resetDiscardsAPendingCaptureAndInvalidatesItsGeneration() {
        CaptureService service = new CaptureService();
        service.requestAfterNextFrame(2);
        service.tick();
        service.tick();
        long generation = service.generation();

        service.reset();

        assertFalse(service.captureReady());
        assertFalse(service.completeProcessing(generation));
        assertFalse(service.timedOut());
    }

    @Test
    void aLostOrStuckCaptureTimesOutSoTheViewfinderCannotStayHidden() {
        CaptureService service = new CaptureService();
        service.requestAfterNextFrame(1);
        service.tick();
        service.tick();
        service.takeGridSize();

        for (int tick = 0; tick < CaptureService.TIMEOUT_TICKS; tick++) service.tick();
        assertTrue(service.timedOut());
    }

    @Test
    void completedProcessingStopsTheWatchdogAndLateResultsAreIgnored() {
        CaptureService service = new CaptureService();
        service.requestAfterNextFrame(1);
        long first = service.generation();
        service.requestAfterNextFrame(1);

        assertFalse(service.completeProcessing(first));
        assertTrue(service.completeProcessing(service.generation()));
        for (int tick = 0; tick <= CaptureService.TIMEOUT_TICKS; tick++) service.tick();
        assertFalse(service.timedOut());
    }
}
