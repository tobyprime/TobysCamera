package dev.tobyscamera.fabric.mixin;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.tobyscamera.fabric.TobysCameraClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class WorldCaptureMixin {
    // 26.3 的 renderLevel() 尾部会调用 render3dHud()，手部在 render3dHud() 内绘制；
    // 通过渲染目标字节码确认 renderItemInHand 仍在 renderLevel 流程里。取景界面打开
    // 期间取消手部，既让取景不被手持物遮挡，也保证 renderLevel 尾部截屏是干净的世界画面。
    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    private void tobyscamera$hideHandsInViewfinder(CameraRenderState cameraState, PlayerRenderState playerState,
            GpuTextureView depthTexture, CallbackInfo callback) {
        if (TobysCameraClient.hideWorldOverlays()) callback.cancel();
    }

    @Inject(method = "renderLevel", at = @At("TAIL"))
    private void tobyscamera$captureWorldBeforeHand(CallbackInfo callback) {
        TobysCameraClient.captureWorldBeforeHand(Minecraft.getInstance());
    }
}
