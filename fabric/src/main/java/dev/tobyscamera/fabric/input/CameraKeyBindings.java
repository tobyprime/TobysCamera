package dev.tobyscamera.fabric.input;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

/** Default bindings for the camera controls; registration happens in the client initializer. */
public final class CameraKeyBindings {
    private CameraKeyBindings() {
    }

    public static int defaultShutterKey() {
        return GLFW.GLFW_MOUSE_BUTTON_LEFT;
    }

    public static int defaultZoomOutKey() {
        return GLFW.GLFW_KEY_MINUS;
    }

    public static int defaultZoomInKey() {
        return GLFW.GLFW_KEY_EQUAL;
    }

    public static KeyMapping viewfinder() {
        return keyboard("key.tobyscamera.viewfinder", GLFW.GLFW_KEY_P);
    }

    public static KeyMapping grid() {
        return keyboard("key.tobyscamera.grid", GLFW.GLFW_KEY_G);
    }

    public static KeyMapping zoomIn() {
        return keyboard("key.tobyscamera.zoom_in", defaultZoomInKey());
    }

    public static KeyMapping zoomOut() {
        return keyboard("key.tobyscamera.zoom_out", defaultZoomOutKey());
    }

    public static KeyMapping composition() {
        return keyboard("key.tobyscamera.composition", GLFW.GLFW_KEY_R);
    }

    public static KeyMapping shutter() {
        return new KeyMapping("key.tobyscamera.shutter", InputConstants.Type.MOUSE, defaultShutterKey(), CameraKeyCategory.value());
    }

    private static KeyMapping keyboard(String name, int key) {
        return new KeyMapping(name, InputConstants.Type.KEYSYM, key, CameraKeyCategory.value());
    }
}
