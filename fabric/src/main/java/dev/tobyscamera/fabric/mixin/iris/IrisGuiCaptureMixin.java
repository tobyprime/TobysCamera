package dev.tobyscamera.fabric.mixin.iris;

import dev.tobyscamera.fabric.TobysCameraClient;
import net.minecraft.client.gui.render.GuiRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Captures after Iris has finished the world but before Minecraft draws the GUI. */
@Mixin(GuiRenderer.class)
public abstract class IrisGuiCaptureMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void tobyscamera$captureWorld(CallbackInfo ci) {
        TobysCameraClient.captureIrisFrame();
    }
}
