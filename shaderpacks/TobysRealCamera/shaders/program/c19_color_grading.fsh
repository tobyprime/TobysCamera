/*
--------------------------------------------------------------------------------

  Photon Shader by SixthSurge

  program/c19_color_grading:
  Apply bloom, color grading and tone mapping then convert to rec. 709

--------------------------------------------------------------------------------
*/

#include "/include/global.glsl"

layout(location = 0) out vec3 scene_color;
layout(location = 1) out vec4 exposure_accum;

/* RENDERTARGETS: 0,17 */

in vec2 uv;

flat in mat3 white_balance_matrix;

// ------------
//   Uniforms
// ------------

uniform sampler2D colortex0; // bloom tiles
uniform sampler2D colortex3; // fog transmittance
uniform sampler2D colortex5; // scene color
uniform sampler2D colortex17; // camera shutter accumulation

uniform float aspectRatio;
uniform float blindness;
uniform float darknessFactor;
uniform float frameTime;
uniform float frameTimeCounter;

uniform vec2 view_res;

uniform float biome_cave;
uniform float time_noon;
uniform float eye_skylight;

uniform vec2 view_pixel_size;

#include "/include/post_processing/tonemap_operators.glsl"
#include "/include/camera.glsl"
#include "/include/utility/bicubic.glsl"
#include "/include/utility/color.glsl"

vec3 get_bloom() {
    // Upsample last bloom tile. 

    vec2 pad_amount = 6.0 * view_pixel_size;
    vec2 uv_src = clamp(uv, pad_amount, 1.0 - pad_amount) * 0.5;

    return BLOOM_UPSAMPLING_FILTER(colortex0, uv_src).rgb;
}

// Color grading

vec3 gain(vec3 x, float k) {
    vec3 a = 0.5 * pow(2.0 * mix(x, 1.0 - x, step(0.5, x)), vec3(k));
    return mix(a, 1.0 - a, step(0.5, x));
}

// Color grading applied before tone mapping
// rgb := color in acescg [0, inf]
float grade_brightness() {
    return 0.83 * GRADE_BRIGHTNESS;
}

vec3 grade_input(vec3 rgb) {
    float brightness = grade_brightness();
    float contrast = 1.00 * GRADE_CONTRAST;
    float saturation = 0.98 * GRADE_SATURATION;

    // Brightness
    rgb *= brightness;

    // Contrast
    const float log_midpoint = log2(0.18);
    rgb = log2(rgb + eps);
    rgb = contrast * (rgb - log_midpoint) + log_midpoint;
    rgb = max0(exp2(rgb) - eps);

    // Saturation
    float lum = dot(rgb, luminance_weights);
    rgb = max0(mix(vec3(lum), rgb, saturation));

    // White balance (identity unless the pack option or camera requests a shift)
    rgb = rgb * rec2020_to_xyz;
    rgb = rgb * white_balance_matrix;
    rgb = rgb * xyz_to_rec2020;

    rgb = max0(rgb);

    return rgb;
}

// Color grading applied after tone mapping
// rgb := color in linear rec.709 [0, 1]
vec3 grade_output(vec3 rgb) {
    // Convert to roughly perceptual RGB for color grading
    rgb = sqrt(rgb);

    // HSL color grading inspired by Tech's color grading setup in Lux Shaders

    const float orange_sat_boost = GRADE_ORANGE_SAT_BOOST;
    const float teal_sat_boost = GRADE_TEAL_SAT_BOOST;
    const float green_sat_boost = GRADE_GREEN_SAT_BOOST;
    const float green_hue_shift = GRADE_GREEN_HUE_SHIFT / 360.0;

    vec3 hsl = rgb_to_hsl(rgb);

    // Oranges
    float orange = isolate_hue(hsl, 30.0, 20.0);
    hsl.y *= 1.0 + orange_sat_boost * orange;

    // Teals
    float teal = isolate_hue(hsl, 210.0, 20.0);
    hsl.y *= 1.0 + teal_sat_boost * teal;

    // Greens
    float green = isolate_hue(hsl, 90.0, 44.0);
    hsl.x += green_hue_shift * green;
    hsl.y *= 1.0 + green_sat_boost * green;

    rgb = hsl_to_rgb(hsl);

    rgb = gain(rgb, 1.05);

    return sqr(rgb);
}

float vignette(vec2 uv) {
    const float vignette_size = 16.0;
    const float vignette_intensity = 0.08 * VIGNETTE_INTENSITY;

    float darkness_pulse = 1.0 - dampen(abs(cos(2.0 * frameTimeCounter)));

    float vignette
        = vignette_size * (uv.x * uv.y - uv.x) * (uv.x * uv.y - uv.y);
    vignette = pow(
        vignette,
        vignette_intensity + 0.1 * biome_cave + 0.3 * blindness
            + 0.2 * darkness_pulse * darknessFactor
    );

    return vignette;
}

void main() {
    ivec2 texel = ivec2(gl_FragCoord.xy);


    scene_color = texelFetch(colortex5, texel, 0).rgb;

    // Shutter exposure accumulation. The sensor integrates the scene radiance
    // over the selected shutter duration; alpha stores the integrated time in
    // seconds so the result is a time-weighted average rather than a gain.
    exposure_accum = vec4(0.0);
    if (camera_in_use()) {
        if (toby_capture_active > 0.5 && toby_shutter_seconds > 0.0) {
            float shutter = max(toby_shutter_seconds, 1e-5);
            vec4 previous_exposure = texelFetch(colortex17, texel, 0);
            float dt = max(frameTime, 0.0);
            if (toby_capture_sample_seconds > 0.0) {
                // Fixed-rate exposure: use the simulated frame interval supplied by
                // the client clock, not wall-clock frame time.
                dt = toby_capture_sample_seconds;
            }
            if (previous_exposure.a <= 0.0) {
                // First frame of the exposure: start a new integration.
                exposure_accum = vec4(scene_color, min(max(dt, 1e-5), shutter));
            } else if (previous_exposure.a < shutter) {
                float added = min(dt, shutter - previous_exposure.a);
                float total = previous_exposure.a + added;
                exposure_accum = vec4(
                    (previous_exposure.rgb * previous_exposure.a + scene_color * added)
                        * rcp(total),
                    total);
            } else {
                exposure_accum = previous_exposure;
            }
            scene_color = exposure_accum.rgb;
        }
    }

    float exposure = texelFetch(colortex5, ivec2(0), 0).a;

#ifdef BLOOM
    vec3 bloom = get_bloom();
    float bloom_intensity = 0.12 * BLOOM_INTENSITY;

    scene_color = mix(scene_color, bloom, bloom_intensity);

#ifdef BLOOMY_FOG
    float fog_transmittance = texture(colortex3, uv * taau_render_scale).x;
    scene_color = mix(
        bloom,
        scene_color,
        pow(fog_transmittance, BLOOMY_FOG_INTENSITY)
    );
#endif
#endif

    scene_color *= exposure;

    scene_color = camera_sensor_noise(scene_color, uv, view_res, frameTimeCounter);

#ifdef VIGNETTE
    scene_color *= vignette(uv);
#endif

    scene_color *= camera_vignette(uv, aspectRatio);

    scene_color = grade_input(scene_color);

#if CAMERA_TONE_CURVE == CAMERA_TONE_SENSOR
    if (camera_in_use()) {
        // Photographic sensor response: scene-linear until the full-well
        // saturation level, then clipped. A mild contrast toe keeps the sensor
        // from lifting blacks, so underexposure loses shadow detail like a real
        // camera instead of merely lowering the whole image.
        scene_color = pow(
            clamp(scene_color / (camera_sensor_white * grade_brightness()),
                0.0, 1.0),
            vec3(1.10));
    } else
#endif
    {
#ifdef TONEMAP_COMPARISON
        scene_color
            = uv.x < 0.5 ? tonemap_left(scene_color) : tonemap_right(scene_color);
#else
        scene_color = tonemap(scene_color);
#endif
    }

    scene_color = clamp01(scene_color * working_to_display_color);
    scene_color = grade_output(scene_color);
    scene_color = camera_grain(scene_color, uv, view_res, frameTimeCounter);

#if 0 // Tonemap plot
	const float scale = 2.0;
	vec2 uv_scaled = uv * scale * vec2(1.0, 1.0 / aspectRatio);
	float x = uv_scaled.x;
	float y = tonemap(vec3(x)).x;

	if (abs(uv_scaled.x - 1.0) < 0.001 * scale) scene_color = vec3(1.0, 0.0, 0.0);
	if (abs(uv_scaled.y - 1.0) < 0.001 * scale) scene_color = vec3(1.0, 0.0, 0.0);
	if (abs(uv_scaled.y - y) < 0.001 * scale) scene_color = vec3(1.0);
#endif
}
