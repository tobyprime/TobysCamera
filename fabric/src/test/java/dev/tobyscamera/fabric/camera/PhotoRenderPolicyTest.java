package dev.tobyscamera.fabric.camera;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tobyscamera.fabric.viewfinder.ViewfinderState;
import org.junit.jupiter.api.Test;

class PhotoRenderPolicyTest {
    @Test
    void hidesWorldOverlaysWhileTheViewfinderIsOpen() {
        assertTrue(PhotoRenderPolicy.hideNameTags(ViewfinderState.VIEWFINDER, false));
        assertTrue(PhotoRenderPolicy.hideNameTags(ViewfinderState.CAPTURING, false));
        assertTrue(PhotoRenderPolicy.hideNameTags(ViewfinderState.PREVIEW, true));
        assertFalse(PhotoRenderPolicy.hideNameTags(ViewfinderState.CLOSED, false));
        assertTrue(PhotoRenderPolicy.hideWorldOverlays(ViewfinderState.VIEWFINDER));
        assertTrue(PhotoRenderPolicy.hideWorldOverlays(ViewfinderState.CAPTURING));
        assertFalse(PhotoRenderPolicy.hideWorldOverlays(ViewfinderState.CLOSED));
    }
}
