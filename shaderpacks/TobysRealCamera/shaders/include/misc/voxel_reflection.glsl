#if !defined INCLUDE_MISC_VOXEL_REFLECTION
#define INCLUDE_MISC_VOXEL_REFLECTION

/*
    World-space voxel ray marcher for reflections.

    The voxel volume is the same one used by colored lights (VOXEL_VOLUME_SIZE,
    1 m cells). Each cell stores:
        0       - air
        1..127  - solid block id
        128..255 - non-solid / transparent marker (skip for reflection geometry)

    The volume is populated when COLORED_LIGHTS is enabled, or when the voxel
    reflection debug view is active.
*/

#include "/include/lighting/lpv/voxelization.glsl"

uniform usampler3D voxel_sampler;

struct VoxelReflectionHit {
    bool hit;
    uint block_id;
    vec3 scene_pos;
    vec3 normal;
};

VoxelReflectionHit trace_voxel_reflection(
    vec3 origin_scene,
    vec3 direction,
    float max_distance,
    float dither,
    uint max_steps
) {
    VoxelReflectionHit result;
    result.hit = false;
    result.block_id = 0u;
    result.scene_pos = vec3(0.0);
    result.normal = vec3(0.0);

    float ray_length = length(direction);
    if (ray_length < 1.0e-6) {
        return result;
    }
    vec3 ray_dir = direction / ray_length;

    vec3 voxel_origin = scene_to_voxel_space(origin_scene);
    if (!is_inside_voxel_volume(voxel_origin)) {
        return result;
    }

    // Degenerate zero components would produce NaNs in the DDA; nudge them to
    // a tiny direction. They are never selected as the next axis because their
    // t_max is astronomically large.
    ray_dir = vec3(
        abs(ray_dir.x) < 1.0e-7 ? 1.0e-7 : ray_dir.x,
        abs(ray_dir.y) < 1.0e-7 ? 1.0e-7 : ray_dir.y,
        abs(ray_dir.z) < 1.0e-7 ? 1.0e-7 : ray_dir.z
    );

    ivec3 cell = ivec3(floor(voxel_origin));
    ivec3 step = ivec3(
        ray_dir.x > 0.0 ? 1 : -1,
        ray_dir.y > 0.0 ? 1 : -1,
        ray_dir.z > 0.0 ? 1 : -1
    );

    vec3 t_delta = abs(1.0 / ray_dir);
    vec3 next_boundary = vec3(cell) + max(vec3(step), vec3(0.0));
    vec3 t_max = (next_boundary - voxel_origin) / ray_dir;

    // Skip the voxel containing the reflecting surface so the ray does not
    // immediately hit its own block.
    vec3 face_normal = vec3(0.0);
    float t = min(t_max.x, min(t_max.y, t_max.z));
    if (t_max.x <= t_max.y && t_max.x <= t_max.z) {
        cell.x += step.x;
        face_normal = vec3(-float(step.x), 0.0, 0.0);
        t_max.x += t_delta.x;
    } else if (t_max.y <= t_max.z) {
        cell.y += step.y;
        face_normal = vec3(0.0, -float(step.y), 0.0);
        t_max.y += t_delta.y;
    } else {
        cell.z += step.z;
        face_normal = vec3(0.0, 0.0, -float(step.z));
        t_max.z += t_delta.z;
    }

    for (uint i = 0u; i < max_steps; ++i) {
        if (t > max_distance) {
            break;
        }
        if (any(lessThan(cell, ivec3(0))) || any(greaterThanEqual(cell, voxel_volume_size))) {
            break;
        }

        uint raw = texelFetch(voxel_sampler, cell, 0).x;
        if (raw != 0u && raw < 128u) {
            result.hit = true;
            result.block_id = raw & 127u;
            result.scene_pos = voxel_to_scene_space(vec3(cell) + 0.5);
            result.normal = face_normal;
            return result;
        }

        if (t_max.x <= t_max.y && t_max.x <= t_max.z) {
            cell.x += step.x;
            t = t_max.x;
            t_max.x += t_delta.x;
            face_normal = vec3(-float(step.x), 0.0, 0.0);
        } else if (t_max.y <= t_max.z) {
            cell.y += step.y;
            t = t_max.y;
            t_max.y += t_delta.y;
            face_normal = vec3(0.0, -float(step.y), 0.0);
        } else {
            cell.z += step.z;
            t = t_max.z;
            t_max.z += t_delta.z;
            face_normal = vec3(0.0, 0.0, -float(step.z));
        }
    }

    return result;
}

#endif // INCLUDE_MISC_VOXEL_REFLECTION
