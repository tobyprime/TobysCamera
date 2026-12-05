package dev.tobyscamera.fabric.compat;

/** Opaque bridge state shared between the camera controller and Iris mixins. */
public final class IrisBridgeState {
    public static volatile boolean uniformMixinApplied;
    public static volatile boolean pipelineMixinApplied;
    public static volatile boolean guiCaptureApplied;
    public static volatile boolean handMixinApplied;
    public static volatile Object renderTargets;
    public static volatile boolean suppressHand;

    private IrisBridgeState() {
    }

    public static void reset() {
        uniformMixinApplied = false;
        pipelineMixinApplied = false;
        guiCaptureApplied = false;
        handMixinApplied = false;
        renderTargets = null;
        suppressHand = false;
    }
}
