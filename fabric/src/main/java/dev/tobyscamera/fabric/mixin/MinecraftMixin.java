package dev.tobyscamera.fabric.mixin;

import dev.tobyscamera.fabric.TobysCameraClient;
import dev.tobyscamera.fabric.viewfinder.ExposureClock;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Drives the fixed-rate exposure clock once per rendered frame. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Inject(method = "runTick", at = @At("HEAD"))
    private void tobyscamera$onRenderFrame(boolean renderOnly, CallbackInfo callback) {
        long now = System.nanoTime();
        ExposureClock.onRenderFrame(now);
        TobysCameraClient.onRenderFrame(now);
    }
}
