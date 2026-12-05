/*
--------------------------------------------------------------------------------

  Photon Shader by SixthSurge

  program/c2_dof
  Calculate depth of field

--------------------------------------------------------------------------------
*/

#include "/include/global.glsl"

layout(location = 0) out vec3 scene_color;

/* RENDERTARGETS: 0 */

in vec2 uv;

// ------------
//   Uniforms
// ------------

uniform sampler2D noisetex;

uniform sampler2D colortex0;
uniform sampler2D colortex13;

uniform sampler2D depthtex0;
uniform sampler2D depthtex1;

uniform mat4 gbufferModelView;
uniform mat4 gbufferModelViewInverse;
uniform mat4 gbufferProjection;
uniform mat4 gbufferProjectionInverse;

uniform float near, far;

uniform float aspectRatio;
uniform float centerDepthSmooth;

uniform int frameCounter;

uniform vec2 view_res;
uniform vec2 view_pixel_size;
uniform vec2 taa_offset;

#include "/include/misc/lod_mod_support.glsl"
#include "/include/utility/random.glsl"
#include "/include/utility/sampling.glsl"
#include "/include/utility/space_conversion.glsl"
#include "/include/camera.glsl"

float view_depth_at(ivec2 texel) {
    float depth = texelFetch(depthtex0, texel, 0).x;
#ifdef LOD_MOD_ACTIVE
    float depth_trans = texelFetch(lod_depth_tex, texel, 0).x;
    float depth_solid = texelFetch(lod_depth_tex_solid, texel, 0).x;
    float depth_lod = is_lod_terrain(depth, depth_solid) ? depth_solid : depth_trans;
    if (is_lod_terrain(depth, depth_lod)) {
        return screen_to_view_space_depth(lod_projection_matrix_inverse, depth_lod);
    }
#endif
    return screen_to_view_space_depth(gbufferProjectionInverse, depth);
}

bool view_is_lod(ivec2 texel) {
#ifdef LOD_MOD_ACTIVE
    float depth = texelFetch(depthtex0, texel, 0).x;
    float depth_trans = texelFetch(lod_depth_tex, texel, 0).x;
    float depth_solid = texelFetch(lod_depth_tex_solid, texel, 0).x;
    float depth_lod = is_lod_terrain(depth, depth_solid) ? depth_solid : depth_trans;
    return is_lod_terrain(depth, depth_lod);
#else
    return false;
#endif
}

// Optical distance of the light that forms this pixel. depthtex0 contains the
// frontmost translucent surface, while depthtex1 contains the opaque scene
// behind it. For a translucent pixel the light comes from behind the layer, so
// its defocus must use the behind depth; otherwise transmitted geometry is
// blurred at the glass surface distance (a near pane makes far content sharp).
float dof_view_depth_at(ivec2 texel) {
    float depth = texelFetch(depthtex0, texel, 0).x;
#ifdef LOD_MOD_ACTIVE
    float depth_trans = texelFetch(lod_depth_tex, texel, 0).x;
    float depth_solid = texelFetch(lod_depth_tex_solid, texel, 0).x;
    float depth_lod = is_lod_terrain(depth, depth_solid) ? depth_solid : depth_trans;
    if (is_lod_terrain(depth, depth_lod)) {
        return screen_to_view_space_depth(lod_projection_matrix_inverse, depth_lod);
    }
#endif
    float behind_depth = texelFetch(depthtex1, texel, 0).x;
    if (behind_depth > depth + 1e-6) depth = behind_depth;
    return screen_to_view_space_depth(gbufferProjectionInverse, depth);
}

float smooth_max(float a, float b, float k) {
    float h = max(k - abs(a - b), 0.0) / k;
    return max(a, b) + h * h * k * 0.25;
}

void camera_depth_of_field(const ivec2 texel, const float mc_depth, const float view_depth,
                           const bool is_lod) {
    if (!camera_dof_active()) {
        scene_color = texelFetch(colortex0, texel, 0).rgb;
        return;
    }
    bool is_sky = !is_lod && mc_depth >= 0.9999;
    if (!is_lod && mc_depth < hand_depth) {
        scene_color = texelFetch(colortex0, texel, 0).rgb;
        return;
    }
    if (!(view_depth > 0.0)) {
        scene_color = texelFetch(colortex0, texel, 0).rgb;
        return;
    }

    int scheme = int(toby_debug_view + 0.5);

    float radius_px = camera_coc_pixels(view_depth, view_res.y);
    float own_radius_px = radius_px;

    float centre_luma = max(dot(texelFetch(colortex0, texel, 0).rgb, vec3(0.2126, 0.7152, 0.0722)), 0.0);
    float max_luma = centre_luma;
    float near_radius_px = 0.0;
    float theta = texelFetch(noisetex, texel & 511, 0).b;
    theta = r1(frameCounter, theta);
    theta *= tau;
    vec2 highlight_step = vec2(view_res.y * 0.06) * view_pixel_size;
    for (int i = 0; i < 8; ++i) {
        vec2 highlight_uv = clamp(uv + vogel_disc_sample(i, 8, theta) * highlight_step,
            vec2(0.0), vec2(1.0));
        ivec2 highlight_texel = ivec2(highlight_uv * taau_render_scale * view_res);
        float highlight_view = dof_view_depth_at(highlight_texel);
        if (is_sky && highlight_view < view_depth - 0.5) {
            near_radius_px = max(near_radius_px, camera_coc_pixels(highlight_view, view_res.y));
        }
        max_luma = max(max_luma, max(dot(textureLod(colortex0, highlight_uv, 0).rgb, vec3(0.2126, 0.7152, 0.0722)), 0.0));
    }
    float highlight = smoothstep(1.0, 3.5, max_luma);
    if (is_sky) {
        radius_px = max(radius_px, near_radius_px * (1.0 + 4.0 * highlight));
    }

    float max_radius_px = min(max(toby_dof_max_radius_px, 1.0), view_res.y * 0.12);

    float near_radius_max = 0.0;
    float near_radius_soft = 0.0;
    float near_weight = 0.0;
    float edge_radius_max = 0.0;
    float edge_radius_soft = 0.0;
    float edge_weight = 0.0;
    if (!is_sky) {
        vec2 near_step = vec2(max_radius_px) * view_pixel_size;
        for (int i = 0; i < 32; ++i) {
            vec2 near_offset = vogel_disc_sample(i, 32, theta);
            vec2 near_uv = clamp(uv + near_offset * near_step,
                vec2(0.0), vec2(1.0));
            ivec2 near_texel = ivec2(near_uv * taau_render_scale * view_res);
            float near_mc = texelFetch(depthtex0, near_texel, 0).x;
            if (near_mc >= 0.9999 || near_mc < hand_depth) continue;
            float near_view = dof_view_depth_at(near_texel);
            if (!(near_view > 0.0)) continue;
            float candidate_radius = min(
                camera_coc_pixels(near_view, view_res.y), max_radius_px);
            float candidate_distance = length(near_offset) * max_radius_px;
            if (candidate_radius < candidate_distance) continue;

            if (candidate_radius > 1.0) {
                float larger = max(candidate_radius, own_radius_px);
                float smaller = min(candidate_radius, own_radius_px);
                // Smooth gates instead of binary thresholds. The old hard
                // `own_radius_px > 1.0` test switched the whole edge spill off at
                // the focus contour, producing a sharp-edged rectangle around an
                // in-focus region. The spill now fades in smoothly as the pixel
                // leaves the focus plane and as the two radii diverge.
                float own_gate = smoothstep(0.5, 2.0, own_radius_px);
                float candidate_gate = smoothstep(0.5, 2.0, candidate_radius);
                float ratio_gate
                    = smoothstep(1.0, 1.35, larger / max(smaller, 0.5));
                float edge_gate = own_gate * candidate_gate * ratio_gate;
                float edge_coverage = smoothstep(0.0, 1.0,
                    (candidate_radius - candidate_distance) / max(candidate_radius * 0.50, 1.0));
                edge_radius_max = max(edge_radius_max, candidate_radius * edge_gate);
                edge_radius_soft = max(edge_radius_soft, candidate_radius * edge_coverage * edge_gate);
                edge_weight += edge_coverage * edge_gate;
            }

            if (near_view >= view_depth - 0.05) continue;
            if (candidate_radius < own_radius_px * 1.25 + 0.5) continue;
            float near_coverage_candidate = smoothstep(0.0, 1.0,
                (candidate_radius - candidate_distance) / max(candidate_radius * 0.50, 1.0));
            near_radius_max = max(near_radius_max, candidate_radius);
            near_radius_soft = max(near_radius_soft,
                candidate_radius * near_coverage_candidate);
            near_weight += near_coverage_candidate;
        }
    }
    float near_coverage = near_weight / 32.0;
    float edge_coverage_total = edge_weight / 32.0;

#ifdef DOF_EDGE_SPILL
    float production_edge_radius = edge_radius_soft;
#else
    float production_edge_radius = 0.0;
#endif

    float gather_radius_px = radius_px;
    if (!is_sky) {
        if (scheme == 0) {
            // Production: converged from mode 1. Near spill is feathered by its
            // coverage so foreground/background boundaries ramp in instead of
            // switching on at full radius.
            float near_part
                = near_radius_max * smoothstep(0.0, 0.30, near_coverage);
            gather_radius_px = max(radius_px, max(near_part, production_edge_radius));
        } else if (scheme == 1) {
            // V1: near spill feather by near coverage.
            float near_part
                = near_radius_max * smoothstep(0.0, 0.30, near_coverage);
            gather_radius_px = max(radius_px, max(near_part, production_edge_radius));
        } else if (scheme == 2) {
            // V2: per-candidate coverage-weighted near radius.
            gather_radius_px = max(radius_px, max(near_radius_soft, production_edge_radius));
        } else if (scheme == 3) {
            // V3: wider feather on both near and edge spill.
            float near_part
                = near_radius_max * smoothstep(0.0, 0.60, near_coverage);
            float edge_part
                = edge_radius_max * smoothstep(0.0, 0.60, edge_coverage_total);
            gather_radius_px = max(radius_px, max(near_part, edge_part));
        } else if (scheme == 4) {
            // V4: smooth maximum between own CoC and the spill radius.
            float spill = max(near_radius_max, production_edge_radius);
            gather_radius_px = smooth_max(radius_px, spill, 12.0);
        } else if (scheme == 5) {
            // V5: linearly mix own radius towards the near candidate radius by coverage.
            float near_part = mix(radius_px, near_radius_max, clamp(near_coverage, 0.0, 1.0));
            gather_radius_px = max(radius_px, max(near_part, production_edge_radius));
        } else {
            gather_radius_px = max(radius_px, max(near_radius_max, production_edge_radius));
        }
    }
    gather_radius_px = min(gather_radius_px, max_radius_px);

    if (gather_radius_px < 0.5) {
        scene_color = texelFetch(colortex0, texel, 0).rgb;
        return;
    }

    float sample_lod = clamp(log2(max(gather_radius_px, 1.0) / 2.0), 0.0, 4.0);
    vec3 color = vec3(0.0);
    for (int i = 0; i < DOF_SAMPLES; ++i) {
        vec2 offset = vogel_disc_sample(i, DOF_SAMPLES, theta);
        vec2 sample_uv = clamp(uv + offset * (vec2(gather_radius_px) * view_pixel_size),
            vec2(0.0), vec2(1.0 - 2.0 * view_pixel_size * rcp(taau_render_scale)));
        color += textureLod(colortex0, sample_uv * taau_render_scale, sample_lod).rgb;
    }
    vec3 result_color = color * rcp(DOF_SAMPLES);

    scene_color = result_color;
}

void main() {
    ivec2 texel = ivec2(gl_FragCoord.xy);

    float mc_depth = texelFetch(depthtex0, texel, 0).x;
    bool is_lod = view_is_lod(texel);
    float view_depth = dof_view_depth_at(texel);

    if (camera_in_use()) {
        int debug_view = int(toby_debug_view + 0.5);
        if (debug_view == 6) {
            // Reference: no depth of field at all, but normal exposure/tonemapping/bloom.
            scene_color = texelFetch(colortex0, texel, 0).rgb;
            return;
        }
        camera_depth_of_field(texel, mc_depth, view_depth, is_lod);
        return;
    }

#if defined DOF
    if (mc_depth < hand_depth) {
        scene_color = texelFetch(colortex0, texel, 0).rgb;
        return;
    };

    // Calculate vogel disk rotation
    float theta = texelFetch(noisetex, texel & 511, 0).b;
    theta = r1(frameCounter, theta);
    theta *= tau;

    // Calculate circle of confusion
    float focus = DOF_FOCUS < 0.0
        ? centerDepthSmooth
        : view_to_screen_space_depth(gbufferProjection, DOF_FOCUS);
    vec2 CoC = min(abs(mc_depth - focus), 0.1) * (DOF_INTENSITY * 0.2 / 1.37)
        * vec2(1.0, aspectRatio) * gbufferProjection[1][1];

    scene_color = vec3(0.0);

    for (int i = 0; i < DOF_SAMPLES; ++i) {
        vec2 offset = vogel_disc_sample(i, DOF_SAMPLES, theta);
        scene_color
            += textureLod(
                   colortex0,
                   clamp(
                       vec2(uv + offset * CoC),
                       vec2(0.0),
                       vec2(1.0 - 2.0 * view_pixel_size * rcp(taau_render_scale))
                   ) * taau_render_scale,
                   0
               )
                   .rgb;
    }

    scene_color *= rcp(DOF_SAMPLES);
#else
    scene_color = texelFetch(colortex0, texel, 0).rgb;
#endif
}
