package com.hunterbuddy.behavior.hunter;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

final class HunterPortalGeometry {
    private static final int MAX_FORWARD = 2;
    private static final int MAX_SIDEWAYS = 1;

    private HunterPortalGeometry() {}

    static boolean acceptedAnchor(BlockPos anchor, BlockPos stand, Direction normal) {
        if (anchor == null || stand == null || normal == null || anchor.getY() != stand.getY() - 1) return false;
        int dx = anchor.getX() - stand.getX();
        int dz = anchor.getZ() - stand.getZ();
        int forward = dx * normal.getOffsetX() + dz * normal.getOffsetZ();
        return forward >= 0 && forward <= MAX_FORWARD && Math.abs(dx * normal.getOffsetZ() - dz * normal.getOffsetX()) <= MAX_SIDEWAYS;
    }

    static BlockPos stand(HunterPortalShape portal, double x, double z) {
        Direction normal = normal(portal, x, z);
        double along = portal.along() == Direction.EAST ? x - portal.base().getX() : z - portal.base().getZ();
        int column = Math.clamp((int) Math.round(along - 0.5), 0, portal.width() - 1);
        return portal.base().offset(normal).offset(portal.along(), column);
    }

    static Direction normal(HunterPortalShape portal, double x, double z) {
        Direction normal = portal.along().rotateYClockwise();
        double side = (x - portal.base().getX() - 0.5) * normal.getOffsetX()
            + (z - portal.base().getZ() - 0.5) * normal.getOffsetZ();
        return side >= 0 ? normal : normal.getOpposite();
    }

    static String portalKey(HunterDimension dimension, HunterPortal portal) { return dimension + ":" + portal.id(); }

    static BlockPos portalPoint(HunterPortal portal) { return BlockPos.ofFloored(portal.x(), portal.y(), portal.z()); }
}
