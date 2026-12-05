package dev.tobyscamera.fabric.mixin;

import dev.tobyscamera.fabric.viewfinder.ExposureClock;
import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Slows the client game clock while the camera is exposing at the fixed sample
 * rate: every rendered frame advances at most one 1/{@code SAMPLE_RATE} second
 * of simulated time instead of the real frame duration.
 */
@Mixin(DeltaTracker.Timer.class)
abstract class DeltaTrackerMixin {
    @Shadow @Final private float msPerTick;
    @Shadow private float deltaTicks;
    @Shadow private float deltaTickResidual;
    @Shadow private long lastMs;

    @Inject(method = "advanceGameTime", at = @At("HEAD"), cancellable = true)
    private void tobyscamera$fixedExposureStep(long now, CallbackInfoReturnable<Integer> callback) {
        if (!ExposureClock.isDilating()) return;

        float wallMilliseconds = Math.max(0.0f, (float) (now - this.lastMs));
        float sampleMilliseconds = 1000.0f / ExposureClock.SAMPLE_RATE;
        float simulatedMilliseconds = Math.min(wallMilliseconds, sampleMilliseconds);
        // Use the fixed base tick length, not the server-reported target: the
        // client must tick once per six samples (20 simulated TPS) regardless of
        // the wall-clock tick rate the integrated server was slowed to.
        float millisecondsPerTick = this.msPerTick;
        if (!(millisecondsPerTick > 0.0f)) millisecondsPerTick = 50.0f;

        this.deltaTicks = simulatedMilliseconds / millisecondsPerTick;
        this.lastMs = now;
        this.deltaTickResidual += this.deltaTicks;
        int wholeTicks = (int) this.deltaTickResidual;
        this.deltaTickResidual -= wholeTicks;
        callback.setReturnValue(wholeTicks);
    }
}
