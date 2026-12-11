package dev.tobyscamera.fabric;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tobyscamera.fabric.viewfinder.CaptureService;
import dev.tobyscamera.fabric.viewfinder.ViewfinderSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class CameraRuntimeStateTest {
    @AfterEach
    void unbind() { CameraRuntimeState.bind(null, null); }

    @Test
    void reportsANeutralCameraBeforeTheClientInitialises() {
        CameraRuntimeState.bind(null, null);

        assertFalse(CameraRuntimeState.isViewfinderOpen());
        assertEquals(1.0f, CameraRuntimeState.viewfinderZoom());
        assertEquals(0.0f, CameraRuntimeState.viewfinderRollRadians());
        assertFalse(CameraRuntimeState.hideNameTags());
        assertFalse(CameraRuntimeState.captureReady());
    }

    @Test
    void followsTheLiveSession() {
        ViewfinderSession session = new ViewfinderSession();
        CaptureService capture = new CaptureService();
        CameraRuntimeState.bind(session, capture);
        session.setZoom(2.0f);
        session.setRollDegrees(90.0f);

        assertFalse(CameraRuntimeState.isViewfinderOpen());
        assertEquals(1.0f, CameraRuntimeState.viewfinderZoom(), "zoom only applies while framing");

        session.open();
        assertTrue(CameraRuntimeState.isViewfinderOpen());
        assertTrue(CameraRuntimeState.hideFirstPersonHands());
        assertEquals(2.0f, CameraRuntimeState.viewfinderZoom());
        assertEquals((float) Math.toRadians(90.0), CameraRuntimeState.viewfinderRollRadians());

        session.pressShutter(1);
        capture.requestAfterNextFrame(1);
        capture.tick();
        assertFalse(CameraRuntimeState.captureReady());
        capture.tick();
        assertTrue(CameraRuntimeState.captureReady());
        assertTrue(CameraRuntimeState.hideNameTags());
    }
}
