package dev.tobyscamera.fabric.mixin.iris;

import dev.tobyscamera.fabric.compat.IrisBridgeState;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.targets.RenderTargets;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Exposes Iris render targets to the mod without importing them into shared camera code. */
@Mixin(value = IrisRenderingPipeline.class, remap = false)
public abstract class IrisPipelineMixin {
    @Shadow(remap = false)
    @Final
    private RenderTargets renderTargets;

    @Inject(method = "<init>", at = @At("TAIL"), remap = false)
    private void tobyscamera$captureRenderTargets(CallbackInfo ci) {
        IrisBridgeState.renderTargets = this.renderTargets;
        IrisBridgeState.pipelineMixinApplied = true;
    }
}
