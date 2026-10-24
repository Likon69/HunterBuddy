package com.hunterbuddy.behavior.hunter;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import net.minecraft.util.math.BlockPos;

final class HunterCrossingTargets {
    static final int REUSE_CHUNKS = 4;
    private static final int SHIFT_RADIUS = 6;
    private static final int SHIFT_SEPARATION = 2;

    private HunterCrossingTargets() {}

    static HunterPortal choosePortal(HunterGrid grid, HunterDimension dimension, HunterCheckPoint source,
                                     Set<String> failed, HunterTrailChunks trail) {
        if (grid == null) return null;
        int cx = source.block().getX() >> 4;
        int cz = source.block().getZ() >> 4;
        return grid.portalIndex.query(cx - REUSE_CHUNKS - 1, cz - REUSE_CHUNKS - 1, cx + REUSE_CHUNKS + 1, cz + REUSE_CHUNKS + 1).stream()
            .filter(portal -> portal.source() == HunterPortal.Source.OBSERVED || portal.source() == HunterPortal.Source.OWN)
            .filter(portal -> !failed.contains(HunterPortalGeometry.portalKey(dimension, portal)))
            .filter(portal -> portalDistance(source, portal) <= REUSE_CHUNKS)
            .filter(portal -> trail.allowed(grid, dimension, (int) Math.floor(portal.x() / 16), (int) Math.floor(portal.z() / 16)))
            .min(Comparator.comparingDouble((HunterPortal portal) -> portalDistance(source, portal))
                .thenComparing(Comparator.comparingLong(HunterPortal::seenAt).reversed()).thenComparing(HunterPortal::id)).orElse(null);
    }

    static double portalDistance(HunterCheckPoint source, HunterPortal portal) {
        return Math.hypot(source.x() - portal.x(), source.z() - portal.z()) / 16;
    }

    static double trailDistance(HunterGrid grid, HunterDimension dimension, HunterPortal portal, HunterTrailChunks trail) {
        return trail.distance(grid, dimension, (int) Math.floor(portal.x() / 16), (int) Math.floor(portal.z() / 16), HunterTrailChunks.ALLOWED_REACH);
    }

    static BlockPos shiftTarget(HunterGrid grid, HunterDimension dimension, BlockPos source, List<BlockPos> tried,
                                double heading, int y, HunterTrailChunks trail) {
        BlockPos best = null;
        boolean bestForward = false;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (int dx = -SHIFT_RADIUS; dx <= SHIFT_RADIUS; dx++) for (int dz = -SHIFT_RADIUS; dz <= SHIFT_RADIUS; dz++) {
            double distance = Math.hypot(dx, dz);
            if (distance > SHIFT_RADIUS) continue;
            int x = (source.getX() >> 4) + dx;
            int z = (source.getZ() >> 4) + dz;
            if (!trail.era(grid, dimension, x, z).trail()
                || tried.stream().anyMatch(pos -> Math.hypot(x - (pos.getX() >> 4), z - (pos.getZ() >> 4)) < SHIFT_SEPARATION)) continue;
            boolean forward = dx * Math.cos(heading) + dz * Math.sin(heading) > 0;
            if (best == null || forward && !bestForward || forward == bestForward && distance < bestDistance) {
                best = new BlockPos(x * 16 + 8, y, z * 16 + 8);
                bestForward = forward;
                bestDistance = distance;
            }
        }
        return best;
    }
}
