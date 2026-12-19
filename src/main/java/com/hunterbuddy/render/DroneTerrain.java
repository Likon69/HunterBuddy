package com.hunterbuddy.render;

import java.util.OptionalDouble;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class DroneTerrain {
    private DroneTerrain() {}

    public static double hitDistance(Level world, Entity entity, Vec3 from, Vec3 to) {
        HitResult hit = world.clip(new ClipContext(
            from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity
        ));

        return hit.getType() == HitResult.Type.MISS ? -1.0 : hit.getLocation().distanceTo(from);
    }

    public static boolean insideBlock(Level world, Vec3 position) {
        BlockPos pos = BlockPos.containing(position);
        return !world.getBlockState(pos).getCollisionShape(world, pos).isEmpty();
    }

    public static OptionalDouble surfaceBelow(Level world, Entity entity, Vec3 from, double depth) {
        HitResult hit = world.clip(new ClipContext(
            from, from.add(0.0, -depth, 0.0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, entity
        ));

        return hit.getType() == HitResult.Type.MISS ? OptionalDouble.empty() : OptionalDouble.of(hit.getLocation().y);
    }

    public static Vec3 clipped(Level world, Entity entity, Vec3 from, Vec3 to, double clearance) {
        double hit = hitDistance(world, entity, from, to);
        if (hit < 0.0) return to;

        Vec3 way = to.subtract(from);
        double length = way.length();
        if (length < 1.0e-6) return from;

        return from.add(way.scale(Math.max(0.0, hit - clearance) / length));
    }
}
