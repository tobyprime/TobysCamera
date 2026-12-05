package dev.tobyscamera.fabric.mixin;

import dev.tobyscamera.fabric.TobysCameraClient;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hides the block selection outline while the viewfinder is open. */
@Mixin(GameRenderer.class)
abstract class BlockOutlineMixin {
    @Inject(method = "shouldRenderBlockOutline", at = @At("HEAD"), cancellable = true)
    private void tobyscamera$hideBlockOutline(CallbackInfoReturnable<Boolean> callback) {
        if (TobysCameraClient.hideWorldOverlays()) callback.setReturnValue(false);
    }
}
