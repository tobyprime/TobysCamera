package dev.tobyscamera.fabric.mixin.iris;

import dev.tobyscamera.fabric.compat.IrisBridgeState;
import dev.tobyscamera.fabric.compat.IrisUniformState;
import net.irisshaders.iris.gl.state.FogMode;
import net.irisshaders.iris.gl.uniform.DynamicUniformHolder;
import net.irisshaders.iris.gl.uniform.FloatSupplier;
import net.irisshaders.iris.gl.uniform.UniformUpdateFrequency;
import net.irisshaders.iris.uniforms.CommonUniforms;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Registers the camera uniforms into every Iris program. Loaded only when Iris is present. */
@Mixin(value = CommonUniforms.class, remap = false)
public abstract class IrisUniformMixin {
    @Inject(method = "addDynamicUniforms", at = @At("TAIL"), remap = false)
    private static void tobyscamera$addCameraUniforms(DynamicUniformHolder uniforms, FogMode fogMode, CallbackInfo ci) {
        IrisBridgeState.uniformMixinApplied = true;
        IrisUniformState.bridgePresent = 1.0f;

        f(uniforms, "toby_bridge_present", () -> IrisUniformState.bridgePresent);
        f(uniforms, "toby_real_mode", () -> IrisUniformState.realMode);
        f(uniforms, "toby_viewfinder_open", () -> IrisUniformState.viewfinderOpen);
        f(uniforms, "toby_capture_active", () -> IrisUniformState.captureActive);
        f(uniforms, "toby_capture_sample_seconds", () -> IrisUniformState.captureSampleSeconds);
        f(uniforms, "toby_flash_enabled", () -> IrisUniformState.flashEnabled);
        f(uniforms, "toby_flash_strength", () -> IrisUniformState.flashStrength);
        f(uniforms, "toby_flash_energy", () -> IrisUniformState.flashEnergy);
        f(uniforms, "toby_mode", () -> IrisUniformState.mode);
        f(uniforms, "toby_aperture_fstop", () -> IrisUniformState.aperture);
        f(uniforms, "toby_shutter_seconds", () -> IrisUniformState.shutterSeconds);
        f(uniforms, "toby_iso", () -> IrisUniformState.iso);
        f(uniforms, "toby_focal_length_mm", () -> IrisUniformState.focalLengthMm);
        f(uniforms, "toby_focus_distance_m", () -> IrisUniformState.focusDistanceM);
        f(uniforms, "toby_sensor_width_mm", () -> IrisUniformState.sensorWidthMm);
        f(uniforms, "toby_sensor_height_mm", () -> IrisUniformState.sensorHeightMm);
        f(uniforms, "toby_coc_limit_mm", () -> IrisUniformState.cocLimitMm);
        f(uniforms, "toby_exposure_stops", () -> IrisUniformState.exposureStops);
        f(uniforms, "toby_ev_comp", () -> IrisUniformState.evComp);
        f(uniforms, "toby_white_balance_k", () -> IrisUniformState.whiteBalanceK);
        f(uniforms, "toby_grain_amount", () -> IrisUniformState.grain);
        f(uniforms, "toby_vignette_amount", () -> IrisUniformState.vignette);
        f(uniforms, "toby_dof_enabled", () -> IrisUniformState.dofEnabled);
        f(uniforms, "toby_motion_blur_amount", () -> IrisUniformState.motionBlur);
        f(uniforms, "toby_dof_max_radius_px", () -> IrisUniformState.dofMaxRadiusPx);
        f(uniforms, "toby_debug_view", () -> IrisUniformState.debugView);
    }

    private static void f(DynamicUniformHolder uniforms, String name, FloatSupplier supplier) {
        uniforms.uniform1f(UniformUpdateFrequency.PER_FRAME, name, supplier);
    }
}
