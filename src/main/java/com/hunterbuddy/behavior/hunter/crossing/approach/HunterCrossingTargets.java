package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCheckPoint;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortal;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailChunks;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;

public final class HunterCrossingTargets {
    static final int REUSE_CHUNKS = 4;
    private static final int SHIFT_RADIUS = 6;
    public static final int SHIFT_REACH_BLOCKS = SHIFT_RADIUS * 16;
    private static final int SHIFT_SEPARATION = 2;

    private final HunterGrid grid;
    private final HunterDimension dimension;
    private final HunterTrailChunks trail;
    private final WorldReader world;
    private final boolean anywhere;

    public HunterCrossingTargets(HunterGrid grid, HunterDimension dimension, HunterTrailChunks trail, WorldReader world) { this(grid, dimension, trail, world, false); }

    public HunterCrossingTargets(HunterGrid grid, HunterDimension dimension, HunterTrailChunks trail, WorldReader world, boolean anywhere) {
        this.anywhere = anywhere;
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

    public boolean dryGroundWithinReach(BlockPos source, List<BlockPos> tried, int y) {
        return shiftTarget(source, tried, 0, y, List.of(point -> HunterGroundBelow.drySolidAt(world, point))) != null;
    }

    public BlockPos shiftTarget(BlockPos source, List<BlockPos> tried, double heading, int y) {
        return shiftTarget(source, tried, heading, y, point -> HunterGroundBelow.targetAllowed(world, point));
    }

    private int examined;
    private int dry;

    int examined() { return examined; }

    int dry() { return dry; }

    record Candidate(BlockPos point, int distance, boolean forward) {}

    BlockPos shiftTarget(BlockPos source, List<BlockPos> tried, double heading, int y, Predicate<BlockPos> allowed) {
        return shiftTarget(source, tried, heading, y, List.of(allowed));
    }

    public BlockPos shiftTarget(BlockPos source, List<BlockPos> tried, double heading, int y, List<Predicate<BlockPos>> passes) {
        List<Candidate> eligible = eligible(source, tried, heading, y);
        examined = eligible.size();
        dry = (int) eligible.stream().filter(candidate -> passes.getFirst().test(candidate.point())).count();
        return pickAcrossPasses(eligible, passes, point -> HunterGroundBelow.drySolidAt(world, point));
    }

    static BlockPos pickAcrossPasses(List<Candidate> eligible, List<Predicate<BlockPos>> passes, Predicate<BlockPos> solid) {
        for (Predicate<BlockPos> pass : passes) {
            BlockPos found = pick(eligible, pass, solid);
            if (found != null) return found;
        }
        return null;
    }

    private List<Candidate> eligible(BlockPos source, List<BlockPos> tried, double heading, int y) {
        List<Candidate> eligible = new ArrayList<>();
        for (int dx = -SHIFT_RADIUS; dx <= SHIFT_RADIUS; dx++) for (int dz = -SHIFT_RADIUS; dz <= SHIFT_RADIUS; dz++) {
            int distance = dx * dx + dz * dz;
            if (distance > SHIFT_RADIUS * SHIFT_RADIUS) continue;
            int x = (source.getX() >> 4) + dx;
            int z = (source.getZ() >> 4) + dz;
            if (!anywhere && !trail.era(grid, dimension, x, z).trail()
                || tried.stream().anyMatch(pos -> Math.hypot(x - (pos.getX() >> 4), z - (pos.getZ() >> 4)) < SHIFT_SEPARATION)) continue;
            eligible.add(new Candidate(new BlockPos(x * 16 + 8, y, z * 16 + 8), distance, dx * Math.cos(heading) + dz * Math.sin(heading) > 0));
        }
        return eligible;
    }

    static BlockPos pick(List<Candidate> eligible, Predicate<BlockPos> allowed, Predicate<BlockPos> solid) {
        Candidate best = null;
        Candidate bestSolid = null;
        for (Candidate candidate : eligible) {
            if (!allowed.test(candidate.point())) continue;
            if (best == null || nearer(candidate.distance(), candidate.forward(), best.distance(), best.forward())) best = candidate;
            if (solid.test(candidate.point()) && (bestSolid == null || nearer(candidate.distance(), candidate.forward(), bestSolid.distance(), bestSolid.forward()))) bestSolid = candidate;
        }
        return bestSolid != null ? bestSolid.point() : best == null ? null : best.point();
    }

    static boolean nearer(int distance, boolean forward, int bestDistance, boolean bestForward) {
        return distance < bestDistance || distance == bestDistance && forward && !bestForward;
    }
}
