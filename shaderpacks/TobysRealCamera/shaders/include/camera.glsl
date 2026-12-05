/*
  TobysCamera camera contracts shared by the mod bridge and Photon passes.
  All uniforms are supplied by the TobysCamera Fabric bridge. Unset uniforms
  default to zero, so camera_in_use() must guard every value.
*/

uniform float toby_bridge_present;
uniform float toby_real_mode;
uniform float toby_viewfinder_open;
uniform float toby_capture_active;
uniform float toby_capture_sample_seconds;
uniform float toby_flash_enabled;
uniform float toby_flash_strength;
uniform float toby_flash_energy;
uniform float toby_mode;
uniform float toby_aperture_fstop;
uniform float toby_shutter_seconds;
uniform float toby_iso;
uniform float toby_focal_length_mm;
uniform float toby_focus_distance_m;
uniform float toby_sensor_width_mm;
uniform float toby_sensor_height_mm;
uniform float toby_coc_limit_mm;
uniform float toby_exposure_stops;
uniform float toby_ev_comp;
uniform float toby_white_balance_k;
uniform float toby_grain_amount;
uniform float toby_vignette_amount;
uniform float toby_dof_enabled;
uniform float toby_motion_blur_amount;
uniform float toby_dof_max_radius_px;
uniform float toby_debug_view;

const float camera_infinity_focus = 1000000000.0;
const float camera_photometric_calibration = 12.5 / 100.0 / 1.2;

// Full-well saturation in exposure-applied scene-linear units. The metered
// 12.5% average is exposed to camera_photometric_calibration; 100% reflectance
// (the sensor's full well) is eight times that level, i.e. three stops above
// the metered average. Highlights beyond this level are lost to clipping.
const float camera_sensor_white = 8.0 * camera_photometric_calibration;

// Camera flash: a short, warm burst from the camera position. The energy factor
// is supplied by the mod (fraction of the current exposure sample covered by the
// flash), so the light is integrated by the shutter accumulation.
const vec3 camera_flash_color = vec3(1.00, 0.97, 0.92);
const float camera_flash_range_m = 8.0;
const float camera_flash_power = 50.0;

bool camera_in_use() {
    // Camera simulation is a viewfinder/capture effect, never a permanent world look.
    return toby_bridge_present > 0.5 && toby_real_mode > 0.5 && toby_viewfinder_open > 0.5;
}

bool camera_dof_active() {
    return camera_in_use() && toby_dof_enabled > 0.5;
}

float camera_focal_mm() {
    return max(toby_focal_length_mm, 1.0);
}

float camera_sensor_height_mm() {
    return max(toby_sensor_height_mm, 1.0);
}

float camera_focus_mm() {
    if (toby_focus_distance_m >= camera_infinity_focus * 0.5) {
        // A finite "infinity" focus so foreground objects still defocus.
        return 1.0e6;
    }
    return max(toby_focus_distance_m, 0.5) * 1000.0;
}

// Physical circle-of-confusion radius in output pixels for a subject depth in metres.
float camera_coc_pixels(float view_depth_m, float image_height_px) {
    if (!camera_in_use()) return 0.0;
    float focal = camera_focal_mm();
    float focus = camera_focus_mm();
    float aperture = max(toby_aperture_fstop, 0.7);
    if (focus <= focal) return 0.0;
    float subject_mm = max(view_depth_m, 0.001) * 1000.0;
    float coc_mm = (focal * focal / (aperture * (focus - focal)))
        * abs(subject_mm - focus) / subject_mm;
    return 0.5 * coc_mm / camera_sensor_height_mm() * image_height_px;
}

// Approximate Gaussian darkening used for the photographic lens vignette.
float camera_vignette(vec2 uv, float aspect_ratio) {
    if (!camera_in_use() || toby_vignette_amount <= 0.0) return 1.0;
    vec2 p = uv * 2.0 - 1.0;
    p.x *= aspect_ratio;
    float r2 = dot(p, p);
    float amount = clamp(toby_vignette_amount, 0.0, 1.0);
    return 1.0 - amount * smoothstep(0.10, 1.65, r2);
}

float camera_hash(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

// Approximate CMOS shot + read noise in scene-linear space before the tone curve.
vec3 camera_sensor_noise(vec3 linear, vec2 uv, vec2 view_res, float seed) {
    if (!camera_in_use()) return linear;
    float gain = max(toby_iso, 25.0) / 100.0;
    float luma = max(dot(linear, vec3(0.2126, 0.7152, 0.0722)), 0.0);
    float shot = 0.0045 * sqrt(gain) * sqrt(luma);
    // Read noise is amplified by the ISO gain; at high ISO it dominates the shadows.
    float read = 0.0005 * gain;
    // At the same ISO and exposure, a smaller sensor collects less light and is noisier.
    float sensor_area = max(toby_sensor_width_mm * toby_sensor_height_mm, 1.0);
    float area_scale = clamp(sensor_area / (36.0 * 24.0), 0.05, 4.0);
    float sigma = (shot + read) / sqrt(area_scale);
    float n0 = camera_hash(uv * view_res + seed * 17.0) - 0.5;
    float n1 = camera_hash(uv * view_res + seed * 23.0 + 17.3) - 0.5;
    float n2 = camera_hash(uv * view_res + seed * 29.0 + 43.7) - 0.5;
    return max(linear + vec3(n0, n1, n2) * sigma * 2.0, 0.0);
}

vec3 camera_grain(vec3 rgb, vec2 uv, vec2 view_res, float frame_counter) {
    if (!camera_in_use() || toby_grain_amount <= 0.0) return rgb;
    float iso = max(toby_iso, 25.0);
    float iso_gain = clamp(log2(iso / 100.0 + 1.0), 0.0, 6.0);
    float amount = clamp(toby_grain_amount, 0.0, 1.0) * (0.18 + iso_gain * 0.10);
    float noise = camera_hash(uv * view_res + frame_counter * 41.0) - 0.5;
    float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
    float mask = mix(1.15, 0.55, clamp(luma, 0.0, 1.0));
    return clamp(rgb + noise * amount * mask, 0.0, 1.0);
}
