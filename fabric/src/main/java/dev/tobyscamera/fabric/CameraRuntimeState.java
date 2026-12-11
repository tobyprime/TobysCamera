package dev.tobyscamera.fabric;

import dev.tobyscamera.fabric.camera.PhotoRenderPolicy;
import dev.tobyscamera.fabric.viewfinder.CaptureService;
import dev.tobyscamera.fabric.viewfinder.ViewfinderSession;
import dev.tobyscamera.fabric.viewfinder.ViewfinderState;

/**
 * Dependency-free view of the camera state that mixins query on hot paths (every input event, every
 * frame, every rendered entity).
 *
 * <p>Mixins must not touch {@link TobysCameraClient} for these checks: doing so would force its static
 * initialisation (key mappings, executors, networking) from whichever game thread first fires an input
 * or render event, and would cost a method call chain on every event even while the camera is unused.
 * This class only references plain state holders, so loading it is free and every query is O(1).
 */
public final class CameraRuntimeState {
    private static volatile ViewfinderSession session;
    private static volatile CaptureService capture;

    private CameraRuntimeState() {
    }

    /** Connects the live session; called once from {@link TobysCameraClient#onInitializeClient()}. */
    public static void bind(ViewfinderSession viewfinder, CaptureService captureService) {
        session = viewfinder;
        capture = captureService;
    }

    /** True while any camera UI owns the view: framing, capturing, previewing or uploading. */
    public static boolean isViewfinderOpen() {
        ViewfinderSession current = session;
        return current != null && current.state() != ViewfinderState.CLOSED;
    }

    public static float viewfinderZoom() {
        ViewfinderSession current = session;
        return current != null && current.zoomActive() ? current.targetZoom() : 1.0f;
    }

    public static float viewfinderRollRadians() {
        ViewfinderSession current = session;
        if (current == null || !current.zoomActive()) return 0.0f;
        float roll = current.composition().rollDegrees();
        return roll == 0.0f ? 0.0f : (float) Math.toRadians(roll);
    }

    public static boolean hideNameTags() {
        ViewfinderSession current = session;
        CaptureService service = capture;
        return current != null && service != null && PhotoRenderPolicy.hideNameTags(current.state(), service.captureReady());
    }

    public static boolean hideFirstPersonHands() {
        ViewfinderSession current = session;
        return current != null && PhotoRenderPolicy.hideFirstPersonHands(current.state());
    }

    /** True only on the frame where the delayed world capture should be taken. */
    public static boolean captureReady() {
        ViewfinderSession current = session;
        CaptureService service = capture;
        return current != null && service != null && current.state() == ViewfinderState.CAPTURING && service.captureReady();
    }
}
