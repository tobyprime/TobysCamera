package dev.tobyscamera.fabric.photography;

import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Area autofocus for the camera. Samples a small grid around the centre of the
 * frame, using block outlines (so flowers, grass and other non-collidable
 * decorative blocks can be focused) as well as entities. The returned target
 * can be tracked while the player or the subject moves.
 */
public final class AutoFocus {
    public static final float MAX_DISTANCE = 256.0f;

    // Half-size of the AF area as a fraction of the half vertical FOV.
    private static final float AF_AREA_FRACTION = 0.08f;
    private static final float ENTITY_LATERAL_TOLERANCE = 0.45f;
    private static final float[] AF_OFFSETS = {-1.0f, -0.5f, 0.0f, 0.5f, 1.0f};

    private AutoFocus() {
    }

    public record Result(float distance, float blockDistance, float entityDistance, int entityHits) {
    }

    public record FocusTarget(Entity entity, Vec3 entityOffset, Vec3 fixedPoint,
                              float distance, Result result) {
    }

    public static float distanceAtCenter(Minecraft client, float partialTick, float verticalFovDegrees) {
        return sample(client, partialTick, verticalFovDegrees).distance();
    }

    public static Result sample(Minecraft client, float partialTick, float verticalFovDegrees) {
        FocusTarget target = acquire(client, partialTick, verticalFovDegrees);
        if (target != null) return target.result();
        return new Result(CameraLadders.INFINITY_FOCUS, Float.POSITIVE_INFINITY,
                Float.POSITIVE_INFINITY, 0);
    }

    /** Acquires a block or entity target inside the AF area. Returns null if nothing was hit. */
    public static FocusTarget acquire(Minecraft client, float partialTick, float verticalFovDegrees) {
        Entity cameraEntity = client.getCameraEntity();
        if (cameraEntity == null || client.level == null) return null;

        Vec3 eye = cameraEntity.getEyePosition(partialTick);
        Vec3 forward = cameraEntity.getViewVector(partialTick).normalize();
        Vec3 worldUp = Math.abs(forward.y) > 0.99
                ? new Vec3(1.0, 0.0, 0.0)
                : new Vec3(0.0, 1.0, 0.0);
        Vec3 right = forward.cross(worldUp);
        if (right.lengthSqr() < 1.0e-6) right = new Vec3(1.0, 0.0, 0.0);
        right = right.normalize();
        Vec3 up = right.cross(forward).normalize();

        float fov = clamp(verticalFovDegrees, 1.0f, 179.0f);
        float tanHalf = (float) Math.tan(Math.toRadians(fov * 0.5f));
        float areaTangent = tanHalf * AF_AREA_FRACTION;

        Vec3 end = eye.add(forward.scale(MAX_DISTANCE));
        AABB search = new AABB(eye, end).inflate(2.0);
        List<Entity> candidates = client.level.getEntities(cameraEntity, search,
                entity -> entity != cameraEntity && entity.isAlive() && entity.isPickable());

        float bestDistance = Float.POSITIVE_INFINITY;
        float nearestBlock = Float.POSITIVE_INFINITY;
        float nearestEntity = Float.POSITIVE_INFINITY;
        int entityHits = 0;
        Vec3 bestBlockPoint = null;
        Entity bestEntity = null;
        Vec3 bestEntityPoint = null;

        for (float offsetY : AF_OFFSETS) {
            for (float offsetX : AF_OFFSETS) {
                Vec3 direction = forward
                        .add(right.scale(areaTangent * offsetX))
                        .add(up.scale(areaTangent * offsetY))
                        .normalize();
                Vec3 rayEnd = eye.add(direction.scale(MAX_DISTANCE));

                BlockHitResult blockHit = client.level.clip(new ClipContext(eye, rayEnd,
                        ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, cameraEntity));
                if (blockHit.getType() != HitResult.Type.BLOCK) {
                    // Some decorative/non-solid blocks have no outline shape; use
                    // their visual shape so flowers and grass remain focusable.
                    blockHit = client.level.clip(new ClipContext(eye, rayEnd,
                            ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, cameraEntity));
                }
                float blockDistance = Float.POSITIVE_INFINITY;
                Vec3 blockPoint = null;
                if (blockHit.getType() == HitResult.Type.BLOCK) {
                    blockPoint = blockHit.getLocation();
                    blockDistance = (float) eye.distanceTo(blockPoint);
                    nearestBlock = Math.min(nearestBlock, blockDistance);
                }

                float entityDistance = Float.POSITIVE_INFINITY;
                Entity entityHit = null;
                Vec3 entityPoint = null;
                for (Entity candidate : candidates) {
                    AABB box = candidate.getBoundingBox().inflate(0.15);
                    Optional<Vec3> intersection = box.clip(eye, rayEnd);
                    float distance;
                    Vec3 point;
                    if (intersection.isPresent()) {
                        point = intersection.get();
                        distance = (float) eye.distanceTo(point);
                    } else if (box.contains(eye)) {
                        point = eye;
                        distance = 0.0f;
                    } else {
                        Vec3 toCenter = box.getCenter().subtract(eye);
                        double along = toCenter.dot(direction);
                        if (along <= 0.0 || along >= MAX_DISTANCE) continue;
                        Vec3 closest = eye.add(direction.scale(along));
                        double lateral = Math.sqrt(Math.max(0.0, box.distanceToSqr(closest)));
                        if (lateral > ENTITY_LATERAL_TOLERANCE) continue;
                        // Fallback: use the closest point on the entity's surface
                        // box to the AF ray, not the entity centre.
                        point = new Vec3(
                                Math.max(box.minX, Math.min(box.maxX, closest.x)),
                                Math.max(box.minY, Math.min(box.maxY, closest.y)),
                                Math.max(box.minZ, Math.min(box.maxZ, closest.z)));
                        distance = (float) eye.distanceTo(point);
                    }
                    entityHits++;
                    if (distance < entityDistance) {
                        entityDistance = distance;
                        entityHit = candidate;
                        entityPoint = point;
                    }
                    nearestEntity = Math.min(nearestEntity, distance);
                }

                float sampleDistance = Math.min(blockDistance, entityDistance);
                if (sampleDistance < bestDistance) {
                    bestDistance = sampleDistance;
                    if (entityDistance <= blockDistance) {
                        bestEntity = entityHit;
                        bestEntityPoint = entityPoint;
                        bestBlockPoint = null;
                    } else {
                        bestEntity = null;
                        bestEntityPoint = null;
                        bestBlockPoint = blockPoint;
                    }
                }
            }
        }

        if (!Float.isFinite(bestDistance)) return null;
        if (bestDistance > MAX_DISTANCE) bestDistance = CameraLadders.INFINITY_FOCUS;

        Vec3 entityOffset = bestEntity != null && bestEntityPoint != null
                ? bestEntityPoint.subtract(bestEntity.position())
                : Vec3.ZERO;

        Result result = new Result(bestDistance, nearestBlock, nearestEntity, entityHits);
        return new FocusTarget(bestEntity, entityOffset, bestBlockPoint, bestDistance, result);
    }

    /** Distance from the current camera position to the locked target, or NaN if lost. */
    public static float distanceToTarget(FocusTarget target, Minecraft client, float partialTick) {
        if (target == null) return Float.NaN;
        Entity cameraEntity = client.getCameraEntity();
        if (cameraEntity == null || client.level == null) return Float.NaN;

        Vec3 eye = cameraEntity.getEyePosition(partialTick);
        if (target.entity != null) {
            Entity entity = target.entity;
            if (!entity.isAlive() || entity.isRemoved() || entity.level() != client.level) {
                return Float.NaN;
            }
            Vec3 point = entity.position().add(target.entityOffset);
            return (float) eye.distanceTo(point);
        }
        if (target.fixedPoint != null) {
            return (float) eye.distanceTo(target.fixedPoint);
        }
        return Float.NaN;
    }

    private static float clamp(float value, float min, float max) {
        return value < min ? min : Math.min(value, max);
    }
}
