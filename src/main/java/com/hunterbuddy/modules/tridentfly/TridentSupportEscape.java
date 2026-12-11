package com.hunterbuddy.modules.tridentfly;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public final class TridentSupportEscape {
    private static final int MAX_PROJECTED_TICKS = 512;
    private BlockPos lastRefused;

    public record Result(boolean allowed, int projectedTicks, double horizontalKmh, boolean logRefusal) {}

    public Result evaluate(MinecraftClient mc, float yaw, float pitch, double supportOffset) {
        BlockPos support = BlockPos.ofFloored(mc.player.getX(), mc.player.getY() - supportOffset, mc.player.getZ());
        double speed = mc.player.getVelocity().horizontalLength() * 72.0;
        if (!mc.world.getBlockState(support).isAir()) return allow(0, speed);
        Box box = mc.player.getBoundingBox();
        Vec3d velocity = mc.player.getVelocity();
        double gravity = mc.player.hasNoGravity() ? 0.0 : mc.player.getAttributeValue(EntityAttributes.GRAVITY);
        boolean slowFalling = mc.player.hasStatusEffect(StatusEffects.SLOW_FALLING);
        for (int tick = 1; tick <= MAX_PROJECTED_TICKS; tick++) {
            if (outside(box, support)) return allow(tick - 1, speed);
            if (box.minY <= support.getY() + 1.0) return refuse(support, tick - 1, speed);
            velocity = rounded(velocity);
            double effectiveGravity = slowFalling && velocity.y <= 0.0 ? Math.min(gravity, 0.01) : gravity;
            Vec3d requested = glide(velocity, yaw, pitch, effectiveGravity);
            if (!finite(requested) || !loaded(mc, box.stretch(requested))) return allow(tick - 1, speed);
            if (mc.world.containsFluid(box.stretch(requested))) return allow(tick - 1, speed);
            Vec3d movement = Entity.adjustMovementForCollisions(mc.player, requested, box, mc.world,
                mc.world.getEntityCollisions(mc.player, box.stretch(requested)));
            double exit = exitTime(box, support, movement);
            double contact = movement.y < 0.0 ? (box.minY - support.getY() - 1.0) / -movement.y : Double.POSITIVE_INFINITY;
            if (exit <= 1.0 && exit < contact) return allow(tick, speed);
            if (contact <= 1.0) return refuse(support, tick, speed);
            box = box.offset(movement);
            velocity = new Vec3d(MathHelper.approximatelyEquals(requested.x, movement.x) ? requested.x : 0.0,
                requested.y == movement.y ? requested.y : 0.0,
                MathHelper.approximatelyEquals(requested.z, movement.z) ? requested.z : 0.0);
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

    private static boolean outside(Box box, BlockPos support) {
        return box.maxX <= support.getX() || box.minX >= support.getX() + 1.0
            || box.maxZ <= support.getZ() || box.minZ >= support.getZ() + 1.0;
    }

    private static double exitTime(Box box, BlockPos support, Vec3d movement) {
        double x = movement.x > 0.0 ? (support.getX() + 1.0 - box.minX) / movement.x
            : movement.x < 0.0 ? (support.getX() - box.maxX) / movement.x : Double.POSITIVE_INFINITY;
        double z = movement.z > 0.0 ? (support.getZ() + 1.0 - box.minZ) / movement.z
            : movement.z < 0.0 ? (support.getZ() - box.maxZ) / movement.z : Double.POSITIVE_INFINITY;
        return Math.min(x, z);
    }

    private static boolean loaded(MinecraftClient mc, Box box) {
        for (int x = MathHelper.floor(box.minX) >> 4; x <= MathHelper.floor(box.maxX) >> 4; x++) {
            for (int z = MathHelper.floor(box.minZ) >> 4; z <= MathHelper.floor(box.maxZ) >> 4; z++) {
                if (!mc.world.getChunkManager().isChunkLoaded(x, z)) return false;
            }
        }
        return true;
    }

    private static boolean finite(Vec3d value) {
        return Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z);
    }

    private static Vec3d rounded(Vec3d velocity) {
        boolean stopped = velocity.horizontalLengthSquared() < 9.0E-6;
        return new Vec3d(stopped ? 0.0 : velocity.x, Math.abs(velocity.y) < 0.003 ? 0.0 : velocity.y,
            stopped ? 0.0 : velocity.z);
    }

    private static Vec3d glide(Vec3d velocity, float yaw, float pitch, double gravity) {
        Vec3d look = Vec3d.fromPolar(pitch, yaw);
        float radians = pitch * (float) (Math.PI / 180.0);
        double horizontalLook = Math.sqrt(look.x * look.x + look.z * look.z);
        double horizontalSpeed = velocity.horizontalLength();
        double cosineSquared = MathHelper.square(Math.cos(radians));
        velocity = velocity.add(0.0, gravity * (-1.0 + cosineSquared * 0.75), 0.0);
        if (velocity.y < 0.0 && horizontalLook > 0.0) {
            double lift = velocity.y * -0.1 * cosineSquared;
            velocity = velocity.add(look.x * lift / horizontalLook, lift, look.z * lift / horizontalLook);
        }
        if (radians < 0.0F && horizontalLook > 0.0) {
            double lift = horizontalSpeed * -MathHelper.sin(radians) * 0.04;
            velocity = velocity.add(-look.x * lift / horizontalLook, lift * 3.2, -look.z * lift / horizontalLook);
        }
        if (horizontalLook > 0.0) {
            velocity = velocity.add((look.x / horizontalLook * horizontalSpeed - velocity.x) * 0.1, 0.0,
                (look.z / horizontalLook * horizontalSpeed - velocity.z) * 0.1);
        }
        return velocity.multiply(0.99F, 0.98F, 0.99F);
    }
}
