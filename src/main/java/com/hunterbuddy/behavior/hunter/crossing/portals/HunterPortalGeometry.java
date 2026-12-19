package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class HunterPortalGeometry {
    private static final int LOCAL_BITS = 4;
    private static final int LOCAL_MASK = (1 << LOCAL_BITS) - 1;
    private static final int HEIGHT_MASK = (1 << 16) - 1;
    private HunterPortalGeometry() {}

    static BlockPos stand(HunterPortalShape portal, double x, double z) {
        Direction normal = normal(portal, x, z);
        double along = portal.along() == Direction.EAST ? x - portal.base().getX() : z - portal.base().getZ();
        int column = Math.clamp((int) Math.round(along - 0.5), 0, portal.width() - 1);
        return portal.base().relative(normal).relative(portal.along(), column);
    }

    static Direction normal(HunterPortalShape portal, double x, double z) {
        Direction normal = portal.along().getClockWise();
        double side = (x - portal.base().getX() - 0.5) * normal.getStepX()
            + (z - portal.base().getZ() - 0.5) * normal.getStepZ();
        return side >= 0 ? normal : normal.getOpposite();
    }

    static BlockPos supportedStand(HunterPortalShape portal, double x, double z, WorldReader world) {
        BlockPos near = stand(portal, x, z);
        if (supported(world, near)) return near;
        BlockPos far = near.relative(normal(portal, x, z), -2);
        return supported(world, far) ? far : near.relative(normal(portal, x, z), -1);
    }

    public static boolean supported(WorldReader world, BlockPos stand) {
        BlockPos below = stand.below();
        if (!world.inBounds(below) || !world.loaded(below)) return false;
        BlockState state = world.state(below);
        return state.getFluidState().isEmpty()
            && Block.isFaceFull(state.getCollisionShape(world.client().level, below), Direction.UP);
    }

    public static boolean floating(WorldReader world, HunterPortalShape shape) {
        BlockPos front = stand(shape, shape.base().getX(), shape.base().getZ());
        return !supported(world, front) && !supported(world, front.relative(facing(shape, front), -2));
    }

    static Direction facing(HunterPortalShape shape, BlockPos stand) {
        return normal(shape, stand.getX() + 0.5, stand.getZ() + 0.5);
    }

    public static String frameId(HunterPortalShape shape) {
        return "frame:" + shape.base().getX() + ":" + shape.base().getY() + ":" + shape.base().getZ() + ":" + shape.along();
    }

    public static boolean legacyFrame(HunterNode node) {
        return node.portalFrame() == null || node.portalFrame().equals("seen:" + node.chunkX() + ":" + node.chunkZ());
    }

    public static boolean matchesFrame(HunterNode node, HunterPortal portal, HunterPortalShape shape) {
        if (!legacyFrame(node)) return node.portalFrame().equals(portal.id());
        BlockPos base = portalPoint(portal);
        if (node.side() == 0 && shape != null) return overlapsChunk(shape, node.chunkX(), node.chunkZ());
        if (node.chunkX() != base.getX() >> LOCAL_BITS || node.chunkZ() != base.getZ() >> LOCAL_BITS) return false;
        if (node.side() == 0) return true;
        return (node.side() & LOCAL_MASK) == (base.getX() & LOCAL_MASK)
            && (node.side() >> LOCAL_BITS & LOCAL_MASK) == (base.getZ() & LOCAL_MASK)
            && (node.side() >> (LOCAL_BITS * 2) & HEIGHT_MASK) == (base.getY() & HEIGHT_MASK);
    }

    private static boolean overlapsChunk(HunterPortalShape shape, int x, int z) {
        for (int column = 0; column < shape.width(); column++) {
            BlockPos point = shape.base().relative(shape.along(), column);
            if (point.getX() >> LOCAL_BITS == x && point.getZ() >> LOCAL_BITS == z) return true;
        }
        return false;
    }

    public static String portalKey(HunterDimension dimension, HunterPortal portal) { return dimension + ":" + portal.id(); }

    public static BlockPos portalPoint(HunterPortal portal) { return BlockPos.containing(portal.x(), portal.y(), portal.z()); }
}
