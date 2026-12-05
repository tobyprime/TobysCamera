package dev.tobyscamera.fabric.mixin;

import dev.tobyscamera.fabric.TobysCameraClient;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.joml.Matrix4f;

@Mixin(GameRenderer.class)
abstract class CameraMixin {
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void tobyscamera$applyViewfinderZoom(Camera camera, float partialTick, boolean useFovSetting, CallbackInfoReturnable<Float> callback) {
        float zoom = TobysCameraClient.viewfinderZoom();
        if (zoom == 1.0f) return;
        // zoom is a ratio of tangents; applying it to the angle directly (as a
        // degree division) only matches the lens FOV for a 70-degree base and
        // drifts badly at wide settings. Convert through tangent space so the
        // rendered vertical FOV is exactly the focal length's lens FOV.
        double halfBase = Math.toRadians(callback.getReturnValueF()) * 0.5;
        callback.setReturnValue((float) Math.toDegrees(2.0 * Math.atan(Math.tan(halfBase) / zoom)));
    }

    @Inject(method = "getProjectionMatrix", at = @At("RETURN"), cancellable = true)
    private void tobyscamera$applyViewfinderRoll(float fov, CallbackInfoReturnable<Matrix4f> callback) {
        float roll = TobysCameraClient.viewfinderRollRadians();
        if (roll != 0.0f) callback.setReturnValue(callback.getReturnValue().rotateZ(roll));
    }

    @Inject(method = "shouldRenderBlockOutline", at = @At("HEAD"), cancellable = true)
    private void tobyscamera$hideBlockOutline(CallbackInfoReturnable<Boolean> callback) {
        if (TobysCameraClient.hideWorldOverlays()) callback.setReturnValue(false);
    }

    @Inject(
        method = "renderLevel",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;renderItemInHand(FZLorg/joml/Matrix4f;)V")
    )
    private void tobyscamera$captureWorldBeforeHand(net.minecraft.client.DeltaTracker deltaTracker, CallbackInfo callback) {
        TobysCameraClient.captureWorldBeforeHand(net.minecraft.client.Minecraft.getInstance());
    }
}
