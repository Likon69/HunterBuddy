package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCheckPoint;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortal;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailChunks;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;

public final class HunterCrossingTargets {
    static final int REUSE_CHUNKS = 4;
    private static final int SHIFT_RADIUS = 6;
    private static final int SHIFT_SEPARATION = 2;

    private final HunterGrid grid;
    private final HunterDimension dimension;
    private final HunterTrailChunks trail;
    private final WorldReader world;

    public HunterCrossingTargets(HunterGrid grid, HunterDimension dimension, HunterTrailChunks trail, WorldReader world) {
        this.grid = grid;
        this.dimension = dimension;
        this.trail = trail;
        this.world = world;
    }

    static HunterPortal choosePortal(HunterGrid grid, HunterDimension dimension, HunterCheckPoint source,
                                     Predicate<HunterPortal> usable, HunterTrailChunks trail) {
        if (grid == null) return null;
        int cx = source.block().getX() >> 4;
        int cz = source.block().getZ() >> 4;
        return grid.portalIndex().query(cx - REUSE_CHUNKS - 1, cz - REUSE_CHUNKS - 1, cx + REUSE_CHUNKS + 1, cz + REUSE_CHUNKS + 1).stream()
            .filter(portal -> portal.source() == HunterPortal.Source.OBSERVED || portal.treatedAsOwn())
            .filter(usable)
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

    public BlockPos shiftTarget(BlockPos source, List<BlockPos> tried, double heading, int y) {
        return shiftTarget(source, tried, heading, y, point -> HunterGroundBelow.targetAllowed(world, point));
    }

    private int examined;
    private int dry;

    int examined() { return examined; }

    int dry() { return dry; }

    BlockPos shiftTarget(BlockPos source, List<BlockPos> tried, double heading, int y, Predicate<BlockPos> allowed) {
        examined = 0;
        dry = 0;
        BlockPos best = null;
        boolean bestForward = false;
        int bestDistance = Integer.MAX_VALUE;
        for (int dx = -SHIFT_RADIUS; dx <= SHIFT_RADIUS; dx++) for (int dz = -SHIFT_RADIUS; dz <= SHIFT_RADIUS; dz++) {
            int distance = dx * dx + dz * dz;
            if (distance > SHIFT_RADIUS * SHIFT_RADIUS) continue;
            int x = (source.getX() >> 4) + dx;
            int z = (source.getZ() >> 4) + dz;
            if (!trail.era(grid, dimension, x, z).trail()
                || tried.stream().anyMatch(pos -> Math.hypot(x - (pos.getX() >> 4), z - (pos.getZ() >> 4)) < SHIFT_SEPARATION)) continue;
            BlockPos candidate = new BlockPos(x * 16 + 8, y, z * 16 + 8);
            examined++;
            if (!allowed.test(candidate)) continue;
            dry++;
            boolean forward = dx * Math.cos(heading) + dz * Math.sin(heading) > 0;
            if (distance < bestDistance || distance == bestDistance && forward && !bestForward) {
                best = candidate;
                bestForward = forward;
                bestDistance = distance;
            }
        }
        return best;
    }
}
