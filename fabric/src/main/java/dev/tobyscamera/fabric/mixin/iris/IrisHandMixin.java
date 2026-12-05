package dev.tobyscamera.fabric.mixin.iris;

import dev.tobyscamera.fabric.compat.IrisBridgeState;
import net.irisshaders.iris.pathways.HandRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hides the first-person hand while the TobysCamera viewfinder is active. */
@Mixin(value = HandRenderer.class, remap = false)
public abstract class IrisHandMixin {
    @Inject(method = {"renderSolid", "renderTranslucent"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void tobyscamera$hideHand(CallbackInfo ci) {
        IrisBridgeState.handMixinApplied = true;
        if (IrisBridgeState.suppressHand) ci.cancel();
    }
}
