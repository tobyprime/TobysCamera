package dev.tobyscamera.fabric.mixin;

import dev.tobyscamera.fabric.CameraRuntimeState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayer.class)
abstract class PlayerMixin {
    // Same zoom path as the vanilla spyglass (isScoping -> 0.1F): Camera.tickFov eases the modifier
    // every tick and vanilla, Iris, Sodium and Voxy all derive their projection and frustum from that one
    // scalar FOV, so no matrix is touched and culling stays aligned with what is drawn.
    @Inject(method = "getFieldOfViewModifier", at = @At("RETURN"), cancellable = true)
    private void tobyscamera$applyViewfinderZoom(boolean firstPerson, float effectScale, CallbackInfoReturnable<Float> callback) {
        float zoom = CameraRuntimeState.viewfinderZoom();
        if (zoom == 1.0f || (Object) this != Minecraft.getInstance().player) return;
        callback.setReturnValue(callback.getReturnValueF() / zoom);
    }
}
