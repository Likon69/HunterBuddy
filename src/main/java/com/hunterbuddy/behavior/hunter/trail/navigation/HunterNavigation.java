package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.crossing.portals.HunterUserPortals;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassageZone;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathQuery;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathResult;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterCellKnowledge;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.following.HunterPredictionAdvance;
import com.hunterbuddy.behavior.hunter.trail.map.HunterMapView;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.util.math.BlockPos;

public final class HunterNavigation {
    private final HunterTrailChunks chunks;
    private final HunterRouteRuntime runtime;
    private final HunterPlayerView player;
    private final HunterSettings settings;
    private final HunterRouteSession session;
    private final HunterUserPortals userPortals;

    private final HunterHighways localHighways = new HunterHighways();
    private static final int NEAREST_TRAIL_REACH = 64;
    private static final int SEGMENT_REACH_CHUNKS = 8;
    private static final int SEGMENT_BOX_CHUNKS = 16;
    private final HunterTrailFronts fronts;
    private final HunterAreaTargets areaTargets;
    private final HunterKnownPaths paths;
    private final HunterHighways highways = new HunterHighways();
    private HunterTuning measuredTuning;



    public HunterSegment nearest(HunterGrid grid, HunterDimension dimension, int x, int z, double heading, HunterTuning tuning, ChunkEra era) {
        return nearest(grid, dimension, x, z, heading, tuning, era, false);
    }

    public HunterSegment nearest(HunterGrid grid, HunterDimension dimension, int x, int z, double heading, HunterTuning tuning, ChunkEra era, boolean anyHeading) {
        return nearest(grid, dimension, x, z, heading, tuning, era, anyHeading, SEGMENT_REACH_CHUNKS, SEGMENT_BOX_CHUNKS);
    }

    public HunterSegment nearest(HunterGrid grid, HunterDimension dimension, int x, int z, double heading, HunterTuning tuning, ChunkEra era, boolean anyHeading,
                                 int reach, int box) {
        return grid.segmentIndex().query(x - box, z - box, x + box, z + box).stream()
            .filter(segment -> segment.era() == era && !grid.traversed().contains(segment.id())
                && !localHighways.follows(dimension, segment, tuning))
            .filter(segment -> anyHeading || Math.abs(Math.IEEEremainder(segment.heading() - heading, Math.PI)) < Math.toRadians(tuning.crossingAngle()))
            .filter(segment -> segment.centerline().stream().anyMatch(key -> Math.hypot(HunterCell.x(key) - x, HunterCell.z(key) - z) <= reach
                && chunks.era(grid, dimension, HunterCell.x(key), HunterCell.z(key)) == era))
            .min(Comparator.comparingDouble(segment -> segment.centerline().stream()
                .mapToDouble(key -> Math.hypot(HunterCell.x(key) - x, HunterCell.z(key) - z)).min().orElse(Double.MAX_VALUE))).orElse(null);
    }

    public HunterBand center(HunterGrid grid, HunterDimension dimension, double x, double z, double heading, int lateral, HunterTuning tuning,
                             ChunkEra era) {
        boolean modern = era == ChunkEra.MODERN_STORED;
        int radius = modern ? 16 : lateral;
        List<HunterBand> bands = new ArrayList<>();
        List<Long> band = new ArrayList<>();
        boolean leftEdge = false;
        boolean previousObserved = false;
        for (int offset = -radius; offset <= radius; offset++) {
            int cx = (int) Math.round(x - Math.sin(heading) * offset);
            int cz = (int) Math.round(z + Math.cos(heading) * offset);
            ChunkEra current = chunks.era(grid, dimension, cx, cz);
            boolean observed = current != ChunkEra.UNSEEN;
            if (current == era
                && localHighways.distance(dimension, cx * 16.0 + 8, cz * 16.0 + 8) > tuning.highwayTolerance()) {
                if (band.isEmpty()) leftEdge = previousObserved;
                band.add(HunterCell.key(cx, cz));
            } else if (!band.isEmpty()) {
                bands.add(new HunterBand(band.get(band.size() / 2), !modern || leftEdge && observed));
                band = new ArrayList<>();
            }
            previousObserved = observed;
        }
        if (!band.isEmpty()) bands.add(new HunterBand(band.get(band.size() / 2), !modern));
        return bands.stream().min(Comparator.comparingDouble(value ->
            Math.hypot(HunterCell.x(value.center()) - x, HunterCell.z(value.center()) - z))).orElse(null);
    }

    public long ahead(long origin, double heading, double distance) {
        return HunterCell.key((int) Math.round(HunterCell.x(origin) + Math.cos(heading) * distance),
            (int) Math.round(HunterCell.z(origin) + Math.sin(heading) * distance));
    }

    public BlockPos point(long key, int y) { return new BlockPos(HunterCell.x(key) * 16 + 8, y, HunterCell.z(key) * 16 + 8); }

    public boolean publicLeg(HunterDimension dimension, BlockPos from, BlockPos to, HunterTuning tuning) {
        if (Math.hypot(to.getX() - from.getX(), to.getZ() - from.getZ()) < 16) return false;
        int publicSamples = 0;
        for (int i = 0; i <= 16; i++) {
            if (localHighways.distance(dimension, from.getX() + (to.getX() - from.getX()) * i / 16.0,
                from.getZ() + (to.getZ() - from.getZ()) * i / 16.0) <= tuning.highwayTolerance()) publicSamples++;
        }
        return publicSamples / 17.0 >= tuning.highwayFollowRatio();
    }

    public HunterTrailChunks trailChunks() { return chunks; }

    public void passageZones(List<HunterPassageZone> zones, Consumer<String> log) { chunks.passageZones(zones, log); }

    public HunterCellKnowledge knowledge(HunterGrid grid, HunterDimension dimension, long cell) { return chunks.knowledge(grid, dimension, cell); }

    public HunterCellKnowledge remembered(HunterGrid grid, HunterDimension dimension, long cell) { return chunks.remembered(grid, dimension, cell); }

    public ChunkEra era(HunterGrid grid, HunterDimension dimension, int x, int z) { return chunks.era(grid, dimension, x, z); }

    public boolean allowed(HunterGrid grid, HunterDimension dimension, int x, int z) { return chunks.allowed(grid, dimension, x, z); }

    public void noteZoneUse(HunterGrid grid, HunterDimension dimension, int x, int z) { chunks.noteZoneUse(grid, dimension, x, z); }

    public double trailDistance(HunterGrid grid, HunterDimension dimension, int x, int z, int reach) {
        return chunks.distance(grid, dimension, x, z, reach);
    }

    public boolean blocked(HunterGrid grid, HunterDimension dimension, int x, int z) {
        return era(grid, dimension, x, z) == ChunkEra.UNSEEN || !allowed(grid, dimension, x, z);
    }

    public boolean knownLine(HunterGrid grid, HunterDimension dimension, double fromX, double fromZ, long to) {
        double dx = HunterCell.x(to) + .5 - fromX;
        double dz = HunterCell.z(to) + .5 - fromZ;
        int x = (int) Math.floor(fromX);
        int z = (int) Math.floor(fromZ);
        int samples = Math.max(1, (int) Math.ceil(Math.hypot(dx, dz) * 2));
        for (int i = 1; i <= samples; i++) {
            int cx = (int) Math.floor(fromX + dx * i / samples);
            int cz = (int) Math.floor(fromZ + dz * i / samples);
            if ((cx != x || cz != z) && blocked(grid, dimension, cx, cz)) return false;
        }
        return true;
    }

    public boolean knownLine(HunterGrid grid, HunterDimension dimension, double fromX, double fromZ, long to, Long2ByteMap cells) {
        double dx = HunterCell.x(to) + .5 - fromX;
        double dz = HunterCell.z(to) + .5 - fromZ;
        int x = (int) Math.floor(fromX);
        int z = (int) Math.floor(fromZ);
        int samples = Math.max(1, (int) Math.ceil(Math.hypot(dx, dz) * 2));
        for (int i = 1; i <= samples; i++) {
            int cx = (int) Math.floor(fromX + dx * i / samples);
            int cz = (int) Math.floor(fromZ + dz * i / samples);
            if (cx == x && cz == z) continue;
            long cell = HunterCell.key(cx, cz);
            byte known = cells.get(cell);
            if (known == 0) {
                known = blocked(grid, dimension, cx, cz) ? (byte) 1 : (byte) 2;
                cells.put(cell, known);
            }
            if (known == 1) return false;
        }
        return true;
    }

    public boolean modernStored(HunterGrid grid, HunterDimension dimension, int x, int z, int corridor) {
        return chunks.era(grid, dimension, x, z) == ChunkEra.MODERN_STORED && localHighways.distance(dimension, x * 16.0 + 8, z * 16.0 + 8) > corridor;
    }

    public Long modernTrail(HunterGrid grid, HunterDimension dimension, int x, int z, int radius, HunterTuning tuning, int corridor) {
        Long nearest = null;
        double best = Double.POSITIVE_INFINITY;
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
            double distance = Math.hypot(dx, dz);
            if (distance > radius || distance >= best) continue;
            if (!modernStored(grid, dimension, x + dx, z + dz, corridor)) continue;
            nearest = HunterCell.key(x + dx, z + dz);
            best = distance;
        }
        return nearest;
    }

    public boolean dataFlightLineValid(double blockX, double blockZ, BlockPos point) {
        HunterGrid grid = runtime.regions().grid();
        return grid != null && knownLine(grid, session.dimension(), blockX / 16, blockZ / 16, HunterCell.key(point.getX() >> 4, point.getZ() >> 4));
    }

    public boolean dataSearchLineOnTrail(int chunkX, int chunkZ) {
        HunterGrid grid = runtime.regions().grid();
        return grid != null && knownLine(grid, session.dimension(), player.x() / 16, player.z() / 16, HunterCell.key(chunkX, chunkZ));
    }

    public ChunkEra eraOf(long cell) {
        return era(runtime.regions().grid(), session.dimension(), HunterCell.x(cell), HunterCell.z(cell));
    }

    private boolean inCorridor(long cell) {
        return highways.distance(session.dimension(), cell) <= settings.integer("modern-highway-corridor");
    }

    public int vd() { HunterGrid grid = runtime.regions().grid(); return grid == null || grid.measuredVd() == 0 ? 4 : grid.measuredVd(); }

    public int x() { return player.feet().getX() >> 4; }

    public int z() { return player.feet().getZ() >> 4; }

    public HunterTuning tuning() {
        if (measuredTuning == null) measuredTuning = settings.tuning();
        return measuredTuning;
    }

    public double distance(long key) { return Math.hypot(HunterCell.x(key) - x(), HunterCell.z(key) - z()); }

    public double travelDistance(HunterGrid grid, double x, double z, long key) {
        long current = HunterCell.key((int) Math.floor(x), (int) Math.floor(z));
        if (grid != null && grid.trailMap().contains(current) && grid.trailMap().contains(key)) return graphDistance(grid, current, key);
        if (paths.straight(grid, session.dimension(), x, z, key)) return distance(key);
        return paths.fieldLength(grid, session.dimension(), x, z, key);
    }

    public double travelDistance(HunterGrid grid, double x, double z, long key, Long2ByteMap cells) {
        long current = HunterCell.key((int) Math.floor(x), (int) Math.floor(z));
        if (grid != null && grid.trailMap().contains(current) && grid.trailMap().contains(key)) return graphDistance(grid, current, key);
        if (paths.straight(grid, session.dimension(), x, z, key, cells)) return distance(key);
        return paths.fieldLength(grid, session.dimension(), x, z, key);
    }

    public HunterPathResult<List<Long>> graphPath(HunterGrid grid, long from, long to) {
        return grid.trailMap().path(from, to, cell -> inCorridor(cell) || userPortalCell(cell));
    }

    private double graphDistance(HunterGrid grid, long from, long to) {
        HunterPathResult<List<Long>> path = graphPath(grid, from, to);
        return path instanceof HunterPathResult.Ready<List<Long>> ready ? HunterPolyline.length(ready.value()) : Double.POSITIVE_INFINITY;
    }

    public boolean frontierTowardHighway(HunterFrontier frontier) {
        HunterGrid grid = runtime.regions().grid();
        HunterTrailMap.Branch branch = grid == null ? null : grid.trailMap().branch(frontier.segment());
        List<Long> line = branch == null ? List.of(frontier.target(), ahead(frontier.target(), frontier.heading(), HunterPredictionAdvance.MAX_BLOCKS / 16))
            : grid.trailMap().oriented(branch, frontier.target());
        HunterTrailExclusions exclusions = trailExclusions();
        return exclusions.towardHighway(line) || userPortalCell(frontier.target())
            || line.size() > 1 && !exclusions.outsideArea(line.get(1)) && !exclusions.allowedStep(line.getFirst(), line.get(1));
    }

    public String unreachableReason(long key) { return paths.blocked(); }

    public Long nearestTrailCell(HunterGrid grid, HunterDimension dimension, int x, int z, int reach) {
        return HunterCell.nearest(x, z, reach, cell -> era(grid, dimension, HunterCell.x(cell), HunterCell.z(cell)).trail());
    }

    public boolean trailCell(long cell) { return trailCell(session.dimension(), cell); }

    public boolean trailCell(HunterDimension dimension, long cell) {
        HunterGrid grid = runtime.regions().grid(dimension);
        return grid != null && era(grid, dimension, HunterCell.x(cell), HunterCell.z(cell)).trail();
    }

    public boolean aboveKnownTrail(long cell) {
        return session.dimension() == HunterDimension.OVERWORLD
            && trailCell(HunterDimension.NETHER, HunterCell.key(Math.floorDiv(HunterCell.x(cell), 8), Math.floorDiv(HunterCell.z(cell), 8)));
    }

    public HunterTrailExclusions trailExclusions() {
        return new HunterTrailExclusions(session.dimension(), settings, session, this::userPortalCell);
    }

    public boolean userPortalCell(long cell) {
        HunterGrid grid = runtime.regions().grid();
        if (grid == null) return false;
        int x = HunterCell.x(cell);
        int z = HunterCell.z(cell);
        return grid.portalIndex().query(x, z, x, z).stream()
            .filter(portal -> (int) Math.floor(portal.x() / 16) == x && (int) Math.floor(portal.z() / 16) == z)
            .anyMatch(portal -> userPortals.isUser(session.dimension(), portal));
    }

    public int nearestTrailReach() { return NEAREST_TRAIL_REACH; }

    public HunterAreaTargets areaTargets() { return areaTargets; }

    public HunterTrailFronts fronts() { return fronts; }

    public HunterHighways highways() { return highways; }

    public HunterKnownPaths paths() { return paths; }


    public void measureTuning(HunterTuning value) { measuredTuning = value; }



    public HunterNavigation(HunterTrailChunks chunks, HunterRouteRuntime runtime, HunterPlayerView player, HunterSettings settings, HunterRouteSession session, HunterRunState runState, HunterUserPortals userPortals) {
        this.chunks = Objects.requireNonNull(chunks);
        this.runtime = runtime;
        this.player = player;
        this.settings = settings;
        this.session = session;
        this.userPortals = userPortals;
        areaTargets = new HunterAreaTargets(session, runtime::log);
        fronts = new HunterTrailFronts(chunks, session, runtime::log);
        paths = new HunterKnownPaths(this, () -> tuning().highwayTolerance(), player::viewDistance,
            () -> settings.integer("analysis-ticks"), runState::clockTick, runtime::log);
    }

}
