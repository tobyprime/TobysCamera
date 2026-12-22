package dev.tobyscamera.fabric.mixin;

import dev.tobyscamera.fabric.CameraRuntimeState;
import dev.tobyscamera.fabric.TobysCameraClient;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class KeyboardHandlerMixin {
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void tobyscamera$handleViewfinderKeys(long handle, int action, KeyEvent event, CallbackInfo callback) {
        if (action != GLFW.GLFW_PRESS || !CameraRuntimeState.isViewfinderOpen()) return;
        boolean consumed = event.key() == GLFW.GLFW_KEY_ESCAPE && TobysCameraClient.handleEscape();
        if (consumed || TobysCameraClient.handleShutterKey(event)) callback.cancel();
    }
}
