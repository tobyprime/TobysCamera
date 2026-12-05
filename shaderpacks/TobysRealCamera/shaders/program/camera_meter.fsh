/*
--------------------------------------------------------------------------------

  TobysCamera metering pass
  Writes a 1x1 result consumed by the Fabric bridge:
  R = metered exposure stops, G = average log2 luminance,
  B = centre view-space depth, A = pack identity sentinel.

--------------------------------------------------------------------------------
*/

#include "/include/global.glsl"

layout(location = 0) out vec4 meter;

/* RENDERTARGETS: 19 */

in vec2 uv;

uniform sampler2D colortex5;
uniform sampler2D depthtex0;

uniform mat4 gbufferProjection;
uniform mat4 gbufferProjectionInverse;
uniform mat4 gbufferModelView;
uniform mat4 gbufferModelViewInverse;

uniform float near, far;

uniform vec2 view_res;
uniform vec2 taa_offset;

#include "/include/utility/color.glsl"
#include "/include/utility/space_conversion.glsl"
#include "/include/camera.glsl"

void main() {
    const int tiles_x = 32;
    const int tiles_y = 18;
    float log_sum = 0.0;
    for (int y = 0; y < tiles_y; ++y) {
        for (int x = 0; x < tiles_x; ++x) {
            vec2 coord = (vec2(x, y) + 0.5) / vec2(tiles_x, tiles_y);
            vec3 rgb = textureLod(colortex5, coord * taau_render_scale, 0).rgb;
            float luminance = max(dot(rgb, luminance_weights), 1e-6);
            log_sum += log2(luminance);
        }
    }
    float average_log = log_sum / float(tiles_x * tiles_y);
    float average_luminance = exp2(average_log);
    float meter_stops = log2(camera_photometric_calibration / max(average_luminance, 1e-6));

    ivec2 centre = ivec2(view_res * 0.5);
    float depth = texelFetch(depthtex0, centre, 0).x;
    float centre_depth = depth >= 0.9999
        ? 0.0
        : screen_to_view_space_depth(gbufferProjectionInverse, depth);

    meter = vec4(meter_stops, average_log, centre_depth, 1.0);
}
