package dev.tobyscamera.fabric.mixin;

import dev.tobyscamera.fabric.CameraRuntimeState;
import dev.tobyscamera.fabric.TobysCameraClient;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
abstract class CameraMixin {
    // Zoom goes through the vanilla spyglass FOV path (see PlayerMixin) so shader packs and culling
    // derive their projection from the same scalar FOV. Only roll needs a rotated projection matrix.
    @Inject(method = "getProjectionMatrix", at = @At("RETURN"), cancellable = true)
    private void tobyscamera$applyViewfinderRoll(float fov, CallbackInfoReturnable<Matrix4f> callback) {
        float roll = CameraRuntimeState.viewfinderRollRadians();
        if (roll != 0.0f) callback.setReturnValue(callback.getReturnValue().rotateZ(roll));
    }

    @Inject(
        method = "renderLevel",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;renderItemInHand(FZLorg/joml/Matrix4f;)V")
    )
    private void tobyscamera$captureWorldBeforeHand(net.minecraft.client.DeltaTracker deltaTracker, CallbackInfo callback) {
        if (CameraRuntimeState.captureReady()) TobysCameraClient.captureWorldBeforeHand(net.minecraft.client.Minecraft.getInstance());
    }
}
