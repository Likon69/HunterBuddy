package com.hunterbuddy.modules.scaffold;

import com.hunterbuddy.modules.regear.util.PlacementUtils;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

final class SupportHit {
    private SupportHit() {}

    static double reach(ScaffoldSettings settings) {
        return Math.min(settings.closestBlockRange.get(), Minecraft.getInstance().player.blockInteractionRange());
    }

    static boolean usable(BlockPos position) {
        Minecraft mc = Minecraft.getInstance();
        return position.getY() >= mc.level.getMinY() && position.getY() <= mc.level.getMaxY()
            && mc.level.getWorldBorder().isWithinBounds(position) && BlockUtils.canPlace(position, true);
    }

    static BlockHitResult find(BlockPos target, Vec3 eye, double reach) {
        Minecraft mc = Minecraft.getInstance();
        BlockHitResult best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Direction side : Direction.values()) {
            BlockPos neighbour = target.relative(side);
            BlockState state = mc.level.getBlockState(neighbour);
            if (state.canBeReplaced() || state.getCollisionShape(mc.level, neighbour).isEmpty()) continue;
            VoxelShape shape = state.getShape(mc.level, neighbour);
            for (AABB box : shape.toAabbs()) {
                Direction face = side.getOpposite();
                Vec3 point = point(box.move(neighbour), face, eye);
                BlockHitResult hit = new BlockHitResult(point, face, neighbour, false);
                double distance = point.distanceToSqr(eye);
                if (distance < bestDistance && visible(hit, eye, reach)) {
                    best = hit;
                    bestDistance = distance;
                }
            }
        }
        return best;
    }

    static BlockHitResult air(BlockPos target, Vec3 eye, double reach) {
        BlockHitResult hit = PlacementUtils.getAirPlaceHit(target, reach);
        return hit != null && visible(hit, eye, reach) ? hit : null;
    }

    static Vec3 point(AABB box, Direction face, Vec3 eye) {
        double x = inset(eye.x, box.minX, box.maxX);
        double y = box.maxY - Math.min(0.05, (box.maxY - box.minY) * 0.25);
        double z = inset(eye.z, box.minZ, box.maxZ);
        return switch (face) {
            case DOWN -> new Vec3(x, box.minY, z);
            case UP -> new Vec3(x, box.maxY, z);
            case NORTH -> new Vec3(x, y, box.minZ);
            case SOUTH -> new Vec3(x, y, box.maxZ);
            case WEST -> new Vec3(box.minX, y, z);
            case EAST -> new Vec3(box.maxX, y, z);
        };
    }

    static boolean inFrontAndReach(BlockHitResult hit, Vec3 eye, double reach) {
        Vec3 normal = Vec3.atLowerCornerOf(hit.getDirection().getUnitVec3i());
        return eye.subtract(hit.getLocation()).dot(normal) > 0.000001
            && hit.getLocation().distanceToSqr(eye) <= reach * reach;
    }

    static boolean visible(BlockHitResult hit, Vec3 eye, double reach) {
        if (!inFrontAndReach(hit, eye, reach)) return false;
        Minecraft mc = Minecraft.getInstance();
        Vec3 end = hit.isInside() ? hit.getLocation() : hit.getLocation().subtract(Vec3.atLowerCornerOf(hit.getDirection().getUnitVec3i()).scale(0.001));
        BlockHitResult traced = mc.level.clip(new ClipContext(eye, end,
            ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
        if (hit.isInside()) {
            return traced.getType() == HitResult.Type.MISS || traced.getBlockPos().equals(hit.getBlockPos());
        }
        return traced.getType() == HitResult.Type.BLOCK && traced.getBlockPos().equals(hit.getBlockPos())
            && traced.getDirection() == hit.getDirection() && traced.getLocation().distanceToSqr(hit.getLocation()) < 0.0001;
    }

    private static double inset(double value, double min, double max) {
        double inset = Math.min(0.05, (max - min) * 0.25);
        return Mth.clamp(value, min + inset, max - inset);
    }
}
