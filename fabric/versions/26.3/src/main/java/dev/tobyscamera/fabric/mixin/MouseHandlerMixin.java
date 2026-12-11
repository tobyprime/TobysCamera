package dev.tobyscamera.fabric.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.tobyscamera.fabric.CameraRuntimeState;
import dev.tobyscamera.fabric.TobysCameraClient;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void tobyscamera$takePhotoOnConfiguredMouseButton(long window, MouseButtonInfo button, int action, CallbackInfo callback) {
        // Every click in the game passes through here; leave without allocating unless the camera is up.
        if (action != InputConstants.PRESS || !CameraRuntimeState.isViewfinderOpen()) return;
        if (TobysCameraClient.handleShutterMouse(new MouseButtonEvent(0.0, 0.0, button))) callback.cancel();
    }
}
