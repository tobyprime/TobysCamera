package dev.tobyscamera.fabric.mixin;

import dev.tobyscamera.fabric.CameraRuntimeState;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
abstract class AvatarRendererMixin {
    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void tobyscamera$hideScoreTextForPhoto(Avatar entity, AvatarRenderState state, float partialTick, CallbackInfo callback) {
        if (CameraRuntimeState.hideNameTags()) state.scoreText = null;
    }
}
