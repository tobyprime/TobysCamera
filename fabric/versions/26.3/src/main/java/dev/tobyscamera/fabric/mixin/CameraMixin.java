package dev.tobyscamera.fabric.mixin;

import dev.tobyscamera.fabric.TobysCameraClient;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
abstract class CameraMixin {
    // 缩放必须在最终 FOV 角度上做切空间换算，才能让渲染视场等于镜头焦距对应的
    // 视场；把它塞进 getFieldOfViewModifier 会受 0.1..1.5 的修饰符钳制，并且在
    // 非 70° 基础 FOV 下产生角度误差。
    @Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
    private void tobyscamera$applyViewfinderZoom(float partialTick, CallbackInfoReturnable<Float> callback) {
        float zoom = TobysCameraClient.viewfinderZoom();
        if (zoom == 1.0f) return;
        double halfBase = Math.toRadians(callback.getReturnValueF()) * 0.5;
        callback.setReturnValue((float) Math.toDegrees(2.0 * Math.atan(Math.tan(halfBase) / zoom)));
    }

    // roll 本质需要旋转矩阵；保留在 extractRenderState 尾部是因为 Iris 与 Voxy
    // 捕获的都是这份 cameraState.projectionMatrix，两条管线的旋转保持一致。
    // 26.3 起 extractRenderState 第二参从 float 改为 DeltaTracker。
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void tobyscamera$applyViewfinderRoll(CameraRenderState state, DeltaTracker partialTick, CallbackInfo callback) {
        float roll = TobysCameraClient.viewfinderRollRadians();
        if (roll == 0.0f) return;
        state.projectionMatrix.rotateZ(roll);
    }
}
