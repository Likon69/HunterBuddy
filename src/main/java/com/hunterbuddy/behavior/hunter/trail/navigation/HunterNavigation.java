package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassageZone;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathQuery;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathResult;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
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
    private final HunterHighways localHighways = new HunterHighways();
    private final HunterTrailChunks chunks;
    private HunterRoute route;
    private static final int NEAREST_TRAIL_REACH = 64;
    private HunterTrailFronts fronts;
    private HunterKnownPaths paths;
    private final HunterHighways highways = new HunterHighways();
    private HunterTuning measuredTuning;

    public HunterNavigation() { this(new HunterTrailChunks()); }

    public HunterNavigation(HunterTrailChunks chunks) { this.chunks = Objects.requireNonNull(chunks); }

    public HunterSegment nearest(HunterGrid grid, HunterDimension dimension, int x, int z, double heading, HunterTuning tuning, ChunkEra era) {
        return nearest(grid, dimension, x, z, heading, tuning, era, false);
    }

    public HunterSegment nearest(HunterGrid grid, HunterDimension dimension, int x, int z, double heading, HunterTuning tuning, ChunkEra era, boolean anyHeading) {
        return grid.segmentIndex().query(x - 16, z - 16, x + 16, z + 16).stream()
            .filter(segment -> segment.era() == era && !grid.traversed().contains(segment.id())
                && !localHighways.follows(dimension, segment, tuning))
            .filter(segment -> anyHeading || Math.abs(Math.IEEEremainder(segment.heading() - heading, Math.PI)) < Math.toRadians(tuning.crossingAngle()))
            .filter(segment -> segment.centerline().stream().anyMatch(key -> Math.hypot(HunterCell.x(key) - x, HunterCell.z(key) - z) <= 8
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

    public Long modernTrail(HunterGrid grid, HunterDimension dimension, int x, int z, int radius, HunterTuning tuning, int corridor) {
        Long nearest = null;
        double best = Double.POSITIVE_INFINITY;
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
            double distance = Math.hypot(dx, dz);
            if (distance > radius || distance >= best) continue;
            if (chunks.era(grid, dimension, x + dx, z + dz) != ChunkEra.MODERN_STORED
                || localHighways.distance(dimension, (x + dx) * 16.0 + 8, (z + dz) * 16.0 + 8) <= corridor) continue;
            nearest = HunterCell.key(x + dx, z + dz);
            best = distance;
        }
        return nearest;
    }

    public boolean trailAllowed(HunterGrid grid, int x, int z) {
        return route.selection().following() && route.selection().contains(HunterCell.key(x, z)) && !trailExclusions().forbidden(HunterCell.key(x, z))
            || route.search().active() && !route.search().dataUnavailable() || route.branch().modernTrail() != null && route.branch().following()
                && route.branch().modernTrail().unseenAllowed(route, x, z)
            || this.allowed(grid, route.session().dimension(), x, z) || grid != null && grid.trailMap().owner(HunterCell.key(x, z)) != null;
    }

    public boolean knownFieldPending() {
        if (!route.branch().noCurrentBranch() || route.crossingApproach().approachKey() != null) return false;
        route.choice().clearFieldPending();
        HunterNode node = route.crossingRun().stayAfterUserCrossing() ? null : route.skipMemory().best();
        if (skipFieldPending(node)) return true;
        if (node != null) return false;
        if (!route.crossingRun().stayAfterUserCrossing() && !route.crossingRun().crossingRefused() && route.branch().frontierExhausted()) {
            route.choice().clearFieldPending();
            node = route.skipMemory().lateBest();
            if (skipFieldPending(node)) return true;
            if (node != null) return false;
        }
        return frontierFieldPending();
    }

    private boolean skipFieldPending(HunterNode node) {
        return route.choice().fieldPending() || node != null && Double.isNaN(nodeDistance(node));
    }

    private boolean frontierFieldPending() {
        route.choice().clearFieldPending();
        route.choice().best();
        boolean ownPortalSearchDue = (!route.crossingRun().stayAfterUserCrossing() && !route.choice().fieldPending() && !route.crossingRun().crossingRefused()
            && route.branch().frontierExhausted());
        if (ownPortalSearchDue) route.ownPortals().noteOwnPortalFieldPending();
        return route.choice().fieldPending();
    }

    private double nodeDistance(HunterNode node) {
        return travelDistance(route.runtime().regions().grid(node.dimension()), route.player().feet().getX() / 16.0, route.player().feet().getZ() / 16.0,
            HunterCell.key(node.chunkX(), node.chunkZ()));
    }

    public ChunkEra eraOf(long cell) {
        return this.era(route.runtime().regions().grid(), route.session().dimension(), HunterCell.x(cell), HunterCell.z(cell));
    }

    private boolean inCorridor(long cell) {
        return highways.distance(route.session().dimension(), cell) <= route.settings().integer("modern-highway-corridor");
    }

    public int vd() { HunterGrid grid = route.runtime().regions().grid(); return grid == null || grid.measuredVd() == 0 ? 4 : grid.measuredVd(); }

    public int x() { return route.player().feet().getX() >> 4; }

    public int z() { return route.player().feet().getZ() >> 4; }

    public HunterTuning tuning() {
        if (measuredTuning == null) measuredTuning = route.settings().tuning();
        return measuredTuning;
    }

    public double distance(long key) { return Math.hypot(HunterCell.x(key) - x(), HunterCell.z(key) - z()); }

    public double travelDistance(HunterGrid grid, double x, double z, long key) {
        long current = HunterCell.key((int) Math.floor(x), (int) Math.floor(z));
        if (grid != null && grid.trailMap().contains(current) && grid.trailMap().contains(key)) return graphDistance(grid, current, key);
        if (paths.straight(grid, route.session().dimension(), x, z, key)) return distance(key);
        return paths.fieldLength(grid, route.session().dimension(), x, z, key);
    }

    public double travelDistance(HunterGrid grid, double x, double z, long key, Long2ByteMap cells) {
        long current = HunterCell.key((int) Math.floor(x), (int) Math.floor(z));
        if (grid != null && grid.trailMap().contains(current) && grid.trailMap().contains(key)) return graphDistance(grid, current, key);
        if (paths.straight(grid, route.session().dimension(), x, z, key, cells)) return distance(key);
        return paths.fieldLength(grid, route.session().dimension(), x, z, key);
    }

    private double graphDistance(HunterGrid grid, long from, long to) {
        HunterPathResult<List<Long>> path = grid.trailMap().path(from, to, cell -> inCorridor(cell) || userPortalCell(cell));
        return path instanceof HunterPathResult.Ready<List<Long>> ready ? HunterPolyline.length(ready.value()) : Double.POSITIVE_INFINITY;
    }

    public boolean frontierTowardHighway(HunterFrontier frontier) {
        HunterGrid grid = route.runtime().regions().grid();
        HunterTrailMap.Branch branch = grid == null ? null : grid.trailMap().branch(frontier.segment());
        List<Long> line = branch == null ? List.of(frontier.target(), this.ahead(frontier.target(), frontier.heading(), HunterPredictionAdvance.MAX_BLOCKS / 16))
            : grid.trailMap().oriented(branch, frontier.target());
        HunterTrailExclusions exclusions = trailExclusions();
        return exclusions.towardHighway(line) || userPortalCell(frontier.target())
            || line.size() > 1 && !exclusions.allowedStep(line.getFirst(), line.get(1));
    }

    public String unreachableReason(long key) { return paths.blocked(); }

    public HunterPathResult<Long> travelWaypoint(long key, String label) {
        HunterPathResult<Long> waypoint = plannedWaypoint(key, label);
        if (waypoint instanceof HunterPathResult.Ready<Long> ready && ready.value() != null) {
            route.movement().checkFlightPath(this.point(ready.value(), route.player().feet().getY()));
        }
        return waypoint;
    }

    private HunterPathResult<Long> plannedWaypoint(long key, String label) {
        HunterGrid grid = route.runtime().regions().grid();
        double x = route.player().x() / 16;
        double z = route.player().z() / 16;
        long current = HunterCell.key((int) Math.floor(x), (int) Math.floor(z));
        if (grid != null && grid.trailMap().contains(current) && grid.trailMap().contains(key)) {
            HunterPathResult<List<Long>> graph = grid.trailMap().path(current, key, cell -> inCorridor(cell) || userPortalCell(cell));
            return graph.map(line -> line.get(Math.min(line.size() - 1, Math.max(1, (int) Math.ceil(route.settings().decimal("native-advance-distance") / 16)))));
        }
        HunterKnownPaths.Travel previous = paths.current();
        HunterPathResult<HunterKnownPaths.Travel> result = paths.travel(new HunterPathQuery(grid, route.session().dimension(), new HunterGroundPoint(x, z), key));
        if (result instanceof HunterPathResult.None<HunterKnownPaths.Travel> && route.branch().modernTrail() != null && grid != null
            && (!this.knowledge(grid, route.session().dimension(), current).trail()
                || route.branch().modernTrail().view() != null && route.branch().modernTrail().view().state() == HunterMapView.EndState.OFF_BRANCH)) {
            route.branch().modernTrail().route(route);
            Long returnPoint = route.branch().modernTrail().recoveryTarget(grid, route.session().dimension(), this, route.player().x(), route.player().z());
            if (returnPoint != null) {
                route.branch().planReturnToTrail(this.point(returnPoint, route.player().feet().getY()));
                return new HunterPathResult.Ready<>(returnPoint);
            }
        }
        if (result instanceof HunterPathResult.None<HunterKnownPaths.Travel> none)
            route.runtime().log("TRAVEL_UNREACHABLE key=" + HunterCell.x(key) + "," + HunterCell.z(key) + " reason=" + none.reason().label());
        if (!(result instanceof HunterPathResult.Ready<HunterKnownPaths.Travel> ready)) return result.map(travel -> key);
        HunterKnownPaths.Travel travel = ready.value();
        if (travel != previous) route.runtime().log(label + " length=" + Math.round(travel.length() * 10) / 10.0 + " straight=" + travel.straight()
            + " waypoints=" + travel.segments() + " highway=" + Math.round(paths.highwayClearance(travel)));
        Long waypoint = paths.waypoint(grid, x, z, route.player().feet(), tuning());
        if (waypoint != null) this.noteZoneUse(grid, route.session().dimension(), HunterCell.x(waypoint), HunterCell.z(waypoint));
        return new HunterPathResult.Ready<>(waypoint);
    }

    public boolean trailCell(long cell) { return eraOf(cell).trail(); }

    public HunterTrailExclusions trailExclusions() {
        return new HunterTrailExclusions(route.session().dimension(), route.settings().integer("modern-highway-corridor"),
            route.settings().decimal("highway-relevance-blocks"), this::userPortalCell);
    }

    public boolean userPortalCell(long cell) {
        HunterGrid grid = route.runtime().regions().grid();
        if (grid == null) return false;
        int x = HunterCell.x(cell);
        int z = HunterCell.z(cell);
        return grid.portalIndex().query(x, z, x, z).stream()
            .filter(portal -> (int) Math.floor(portal.x() / 16) == x && (int) Math.floor(portal.z() / 16) == z)
            .anyMatch(portal -> route.ownPortals().userPortals().isUser(route.session().dimension(), portal));
    }

    public int nearestTrailReach() { return NEAREST_TRAIL_REACH; }

    public HunterTrailFronts fronts() { return fronts; }

    public HunterHighways highways() { return highways; }

    public HunterKnownPaths paths() { return paths; }

    public void initializeFronts(HunterTrailFronts value) { fronts = value; }

    public void measureTuning(HunterTuning value) { measuredTuning = value; }

    public void initializePaths(HunterKnownPaths value) { paths = value; }

    public void bindRoute(HunterRoute route) { this.route = route; }
}
