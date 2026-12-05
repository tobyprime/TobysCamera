package dev.tobyscamera.fabric.input;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

public final class CameraKeyBindings {
    private CameraKeyBindings() {
    }

    public static int defaultShutterKey() {
        return GLFW.GLFW_MOUSE_BUTTON_LEFT;
    }

    public static int defaultZoomOutKey() {
        return GLFW.GLFW_KEY_MINUS;
    }

    public static int defaultCameraPanelKey() {
        return GLFW.GLFW_KEY_C;
    }

    public static int defaultAutofocusKey() {
        return GLFW.GLFW_KEY_V;
    }

    public static int defaultAeLockKey() {
        return GLFW.GLFW_KEY_B;
    }

    public static int defaultGalleryKey() {
        return GLFW.GLFW_KEY_J;
    }

    public static int defaultDebugViewKey() {
        return GLFW.GLFW_KEY_F9;
    }

    public static int defaultFlashKey() {
        return GLFW.GLFW_KEY_H;
    }

    public static int defaultZoomInKey() {
        return GLFW.GLFW_KEY_EQUAL;
    }

    public static KeyMapping shutter() {
        return new KeyMapping("key.tobyscamera.shutter", InputConstants.Type.MOUSE, defaultShutterKey(), CameraKeyCategory.value());
    }
}
