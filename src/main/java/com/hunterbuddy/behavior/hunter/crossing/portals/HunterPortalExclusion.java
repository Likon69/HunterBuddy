package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.function.Function;
import java.util.function.Predicate;

public final class HunterPortalExclusion {
    private static final double EXCLUSION_BLOCKS = 128;
    private static final double NETHER_SCALE = 8;
    private static final double BLOCKS_PER_CHUNK = 16;

    public boolean excluded(HunterNode node, Function<HunterDimension, HunterGrid> grids) {
        return near(node, grids, portal -> portal.source() != HunterPortal.Source.INFERRED);
    }

    public boolean ownNear(HunterNode node, Function<HunterDimension, HunterGrid> grids) {
        return near(node, grids, portal -> portal.treatedAsOwn());
    }

    private boolean near(HunterNode node, Function<HunterDimension, HunterGrid> grids, Predicate<HunterPortal> counted) {
        double x = node.dimension() == HunterDimension.NETHER ? node.x() * NETHER_SCALE : node.x();
        double z = node.dimension() == HunterDimension.NETHER ? node.z() * NETHER_SCALE : node.z();
        for (HunterDimension dimension : HunterDimension.values()) {
            HunterGrid grid = grids.apply(dimension);
            if (grid != null && nearIn(grid, dimension, x, z, counted)) return true;
        }
        return false;
    }

    private boolean nearIn(HunterGrid grid, HunterDimension dimension, double x, double z, Predicate<HunterPortal> counted) {
        double scale = dimension == HunterDimension.NETHER ? NETHER_SCALE : 1;
        double localX = x / scale / BLOCKS_PER_CHUNK;
        double localZ = z / scale / BLOCKS_PER_CHUNK;
        int radius = (int) Math.ceil(EXCLUSION_BLOCKS / scale / BLOCKS_PER_CHUNK) + 1;
        for (HunterPortal portal : grid.portalIndex().query((int) Math.floor(localX) - radius, (int) Math.floor(localZ) - radius,
            (int) Math.floor(localX) + radius, (int) Math.floor(localZ) + radius)) {
            if (counted.test(portal) && Math.abs(portal.x() * scale - x) <= EXCLUSION_BLOCKS && Math.abs(portal.z() * scale - z) <= EXCLUSION_BLOCKS) return true;
        }
        return false;
    }
}
