#if !defined INCLUDE_LIGHTING_CAMERA_FLASH
#define INCLUDE_LIGHTING_CAMERA_FLASH

#include "/include/camera.glsl"

/*
 * Camera flash evaluated as a point light at the lens position. The light is
 * co-located with the camera, so its direction is the view vector and there is
 * no shadowing for visible surfaces. The BRDF evaluation includes both diffuse
 * and specular reflection of the flash; the latter is what makes the flash
 * visible on smooth surfaces and in reflections.
 */
vec3 camera_flash_contribution(
    Material material,
    vec3 position_view,
    float NoV,
    float surface_alpha
) {
    if (!camera_in_use() || toby_flash_enabled <= 0.5
        || toby_capture_active <= 0.5 || toby_flash_energy <= 0.0) {
        return vec3(0.0);
    }

    float flash_distance = length(position_view);
    float attenuation
        = toby_flash_strength * camera_flash_power * toby_flash_energy
        / (1.0 + (flash_distance / camera_flash_range_m) * (flash_distance / camera_flash_range_m));
    if (attenuation <= 0.0) return vec3(0.0);

    float NoL = clamp01(NoV);
    float alpha_squared = material.roughness * material.roughness;
    float distribution = distribution_ggx(NoL * NoL, alpha_squared);
    float visibility = v2_smith_ggx(max(NoL, 1e-2), max(NoV, 1e-2), alpha_squared);

    vec3 fresnel;
    if (material.is_hardcoded_metal) {
        fresnel = fresnel_lazanyi_2019(1.0, material.f0, material.f82);
    } else if (material.is_metal) {
        fresnel = fresnel_schlick(1.0, material.albedo);
    } else {
        fresnel = fresnel_dielectric(1.0, material.f0.x);
    }
    vec3 specular_tint
        = mix(vec3(1.0), material.albedo, float(material.is_hardcoded_metal));
    vec3 specular
        = min(NoL * distribution * visibility * fresnel * specular_tint, vec3(4.0));

    vec3 diffuse = material.albedo * NoL * surface_alpha;

    return camera_flash_color * attenuation * (diffuse + specular);
}
#endif
