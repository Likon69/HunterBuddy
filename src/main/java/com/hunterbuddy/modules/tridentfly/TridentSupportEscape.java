package com.hunterbuddy.modules.tridentfly;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class TridentSupportEscape {
    private static final int MAX_PROJECTED_TICKS = 512;
    private BlockPos lastRefused;

    public record Result(boolean allowed, int projectedTicks, double horizontalKmh, boolean logRefusal) {}

    public Result evaluate(Minecraft mc, float yaw, float pitch, double supportOffset) {
        BlockPos support = BlockPos.containing(mc.player.getX(), mc.player.getY() - supportOffset, mc.player.getZ());
        double speed = mc.player.getDeltaMovement().horizontalDistance() * 72.0;
        if (!mc.level.getBlockState(support).isAir()) return allow(0, speed);
        AABB box = mc.player.getBoundingBox();
        Vec3 velocity = mc.player.getDeltaMovement();
        double gravity = mc.player.isNoGravity() ? 0.0 : mc.player.getAttributeValue(Attributes.GRAVITY);
        boolean slowFalling = mc.player.hasEffect(MobEffects.SLOW_FALLING);
        for (int tick = 1; tick <= MAX_PROJECTED_TICKS; tick++) {
            if (outside(box, support)) return allow(tick - 1, speed);
            if (box.minY <= support.getY() + 1.0) return refuse(support, tick - 1, speed);
            velocity = rounded(velocity);
            double effectiveGravity = slowFalling && velocity.y <= 0.0 ? Math.min(gravity, 0.01) : gravity;
            Vec3 requested = glide(velocity, yaw, pitch, effectiveGravity);
            if (!finite(requested) || !loaded(mc, box.expandTowards(requested))) return allow(tick - 1, speed);
            if (mc.level.containsAnyLiquid(box.expandTowards(requested))) return allow(tick - 1, speed);
            Vec3 movement = Entity.collideBoundingBox(mc.player, requested, box, mc.level,
                mc.level.getEntityCollisions(mc.player, box.expandTowards(requested)));
            double exit = exitTime(box, support, movement);
            double contact = movement.y < 0.0 ? (box.minY - support.getY() - 1.0) / -movement.y : Double.POSITIVE_INFINITY;
            if (exit <= 1.0 && exit < contact) return allow(tick, speed);
            if (contact <= 1.0) return refuse(support, tick, speed);
            box = box.move(movement);
            velocity = new Vec3(Mth.equal(requested.x, movement.x) ? requested.x : 0.0,
                requested.y == movement.y ? requested.y : 0.0,
                Mth.equal(requested.z, movement.z) ? requested.z : 0.0);
        }
        return allow(MAX_PROJECTED_TICKS, speed);
    }

    private Result allow(int ticks, double speed) {
        lastRefused = null;
        return new Result(true, ticks, speed, false);
    }

    private Result refuse(BlockPos support, int ticks, double speed) {
        boolean distinct = !support.equals(lastRefused);
        lastRefused = support;
        return new Result(false, ticks, speed, distinct);
    }

    private static boolean outside(AABB box, BlockPos support) {
        return box.maxX <= support.getX() || box.minX >= support.getX() + 1.0
            || box.maxZ <= support.getZ() || box.minZ >= support.getZ() + 1.0;
    }

    private static double exitTime(AABB box, BlockPos support, Vec3 movement) {
        double x = movement.x > 0.0 ? (support.getX() + 1.0 - box.minX) / movement.x
            : movement.x < 0.0 ? (support.getX() - box.maxX) / movement.x : Double.POSITIVE_INFINITY;
        double z = movement.z > 0.0 ? (support.getZ() + 1.0 - box.minZ) / movement.z
            : movement.z < 0.0 ? (support.getZ() - box.maxZ) / movement.z : Double.POSITIVE_INFINITY;
        return Math.min(x, z);
    }

    private static boolean loaded(Minecraft mc, AABB box) {
        for (int x = Mth.floor(box.minX) >> 4; x <= Mth.floor(box.maxX) >> 4; x++) {
            for (int z = Mth.floor(box.minZ) >> 4; z <= Mth.floor(box.maxZ) >> 4; z++) {
                if (!mc.level.getChunkSource().hasChunk(x, z)) return false;
            }
        }
        return true;
    }

    private static boolean finite(Vec3 value) {
        return Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z);
    }

    private static Vec3 rounded(Vec3 velocity) {
        boolean stopped = velocity.horizontalDistanceSqr() < 9.0E-6;
        return new Vec3(stopped ? 0.0 : velocity.x, Math.abs(velocity.y) < 0.003 ? 0.0 : velocity.y,
            stopped ? 0.0 : velocity.z);
    }

    private static Vec3 glide(Vec3 velocity, float yaw, float pitch, double gravity) {
        Vec3 look = Vec3.directionFromRotation(pitch, yaw);
        float radians = pitch * (float) (Math.PI / 180.0);
        double horizontalLook = Math.sqrt(look.x * look.x + look.z * look.z);
        double horizontalSpeed = velocity.horizontalDistance();
        double cosineSquared = Mth.square(Math.cos(radians));
        velocity = velocity.add(0.0, gravity * (-1.0 + cosineSquared * 0.75), 0.0);
        if (velocity.y < 0.0 && horizontalLook > 0.0) {
            double lift = velocity.y * -0.1 * cosineSquared;
            velocity = velocity.add(look.x * lift / horizontalLook, lift, look.z * lift / horizontalLook);
        }
        if (radians < 0.0F && horizontalLook > 0.0) {
            double lift = horizontalSpeed * -Mth.sin(radians) * 0.04;
            velocity = velocity.add(-look.x * lift / horizontalLook, lift * 3.2, -look.z * lift / horizontalLook);
        }
        if (horizontalLook > 0.0) {
            velocity = velocity.add((look.x / horizontalLook * horizontalSpeed - velocity.x) * 0.1, 0.0,
                (look.z / horizontalLook * horizontalSpeed - velocity.z) * 0.1);
        }
        return velocity.multiply(0.99F, 0.98F, 0.99F);
    }
}
