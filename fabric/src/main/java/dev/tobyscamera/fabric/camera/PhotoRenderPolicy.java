package dev.tobyscamera.fabric.camera;

import dev.tobyscamera.fabric.viewfinder.ViewfinderState;

public final class PhotoRenderPolicy {
    private PhotoRenderPolicy() { }

    public static boolean hideNameTags(ViewfinderState state, boolean captureReady) {
        // While the viewfinder is open the camera view must stay clean: no name
        // tags, score text, block outlines or similar world overlays.
        return state != ViewfinderState.CLOSED;
    }

    public static boolean hideWorldOverlays(ViewfinderState state) {
        return state != ViewfinderState.CLOSED;
    }
}
