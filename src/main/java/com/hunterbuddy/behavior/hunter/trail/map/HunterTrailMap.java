package com.hunterbuddy.behavior.hunter.trail.map;

import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathResult;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterCellKnowledge;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.following.HunterBranchProgress;
import com.hunterbuddy.behavior.hunter.trail.following.HunterRouteTrace;
import com.hunterbuddy.behavior.hunter.trail.following.HunterViewEnd;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailExclusions;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterTopologyResult;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.LongPredicate;

public final class HunterTrailMap {
    private final HunterTrailGraph geometry = new HunterTrailGraph(this);
    private final HunterTrailHead head = new HunterTrailHead(geometry, this);
    private final HunterTrailCursor cursorState = head.cursorState();

    public static final int REENGAGE_TICKS = 40;

    private static final int LOCAL_TANGENT_CELLS = 5;

    private static final int REGION_CHUNKS = 32;

    private static final int FRONT_SCAN_CHUNKS = 12;
    private static final int TIP_FRONT_LOG_TICKS = 20;

    private final Map<String, Long> frontierOrder = new LinkedHashMap<>();
    private long nextFrontier;

    private final Map<String, Long> frontierRegions = new HashMap<>();

    private long tipFrontLoggedAt = -TIP_FRONT_LOG_TICKS;

    public void residentRegions(Set<Long> regions) { geometry.residentRegions(regions); }
    public long revision() { return geometry.revision(); }
    public Branch branch(String id) { return geometry.branch(id); }
    public void logger(Consumer<String> sink, long tick) { geometry.logger(sink, tick); }
    public void crossingAngle(double degrees) { cursorState.crossingAngle(degrees); }
    public Set<Long> dirtyRegions() { return geometry.dirtyRegions(); }

    public void enqueue(HunterFrontier frontier) {
        String key = frontier.segment().isEmpty() ? frontier.id() : frontier.segment();
        frontierOrder.computeIfAbsent(key, id -> ++nextFrontier);
        Branch branch = geometry.branchTable().get(key);
        frontierRegions.put(key, branch == null ? HunterRegion.key(HunterCell.x(frontier.target()), HunterCell.z(frontier.target())) : branch.owner());
    }

    public long order(String id) { return frontierOrder.getOrDefault(id, Long.MAX_VALUE); }

    public record Branch(String id, String parent, List<Long> line, double width) {
        public Branch { line = List.copyOf(line); }
        public long owner() { long cell = line.get(line.size() / 2); return HunterRegion.key(HunterCell.x(cell), HunterCell.z(cell)); }
    }
    public record Port(String branch, long cell) {}
    public record Junction(String id, long cell, List<Port> ports) {
        public Junction { ports = List.copyOf(ports); }
    }
    public record Saved(List<Branch> branches, Map<String, Set<String>> covered, Map<String, Double> cursors,
                        Map<String, Integer> directions, Map<String, Long> frontierOrder, List<Junction> junctions,
                        List<HunterRouteTrace.Piece> traces, List<HunterLineBit> bits) {}
    public record Ray(long last, List<Long> cells, HunterCellKnowledge.State termination, double direction) {
        boolean open() { return termination == HunterCellKnowledge.State.UNKNOWN || termination == HunterCellKnowledge.State.PENDING; }
    }
    public record Tip(long cell, double tangent, List<Ray> rays, boolean closed) {}
    record View(HunterGrid grid, HunterDimension dimension, HunterNavigation navigation, HunterTrailExclusions exclusions) {
        HunterCellKnowledge knowledge(long cell) { return navigation.knowledge(grid, dimension, cell); }
    }

    public Map<String, String> consolidate(HunterTopologyResult result, Consumer<String> sink) { return geometry.consolidate(result, sink); }

    long cursorCell(Branch branch) { return cursorState.cursorCell(branch); }

    void remapCursor(Branch previous, Branch branch) { cursorState.remapCursor(previous, branch); }

    public long keepBitsNanos() { return geometry.keepBitsNanos(); }

    public List<HunterLineBit> bits(String id) { return geometry.bits(id); }

    Branch engage(HunterGroundPoint player, double heading) { return cursorState.engage(player, heading); }

    public boolean covers(HunterGroundPoint player) { return cursorState.covers(player); }

    public boolean under(HunterGroundPoint player) { return cursorState.under(player); }

    public Long nearestCell(HunterGroundPoint point) { return cursorState.nearestCell(point); }

    public Branch nearest(HunterGroundPoint point, int radius) { return cursorState.nearest(point, radius); }

    public Branch seed(List<Long> line, double width, HunterGroundPoint player) { return cursorState.seed(line, width, player); }

    public void select(String id, long entrance, double heading) { cursorState.select(id, entrance, heading); }
    public void release() { cursorState.release(); }
    public String engaged() { return cursorState.engaged(); }

    public List<Long> courseLine() { return cursorState.courseLine(); }
    public String owner(long cell) { return geometry.owner(cell); }
    public double travelHeading() { return cursorState.travelHeading(); }
    public double settledHeading() { return cursorState.settledHeading(); }
    public List<Branch> branches() { return geometry.branches(); }
    public List<Branch> around(int x, int z, int radius) { return geometry.around(x, z, radius); }
    public List<Junction> junctions() { return geometry.junctions(); }
    public Tip tip(String id) { return head.tip(id); }
    HunterViewEnd prediction() { return head.prediction(); }

    public double width() { return cursorState.width(); }
    public boolean followed(long cell, double width) { return cursorState.followed(cell, width); }
    public double cursor() { return cursorState.cursor(); }
    public double tangent() { return cursorState.tangent(); }

    public HunterBranchProgress progression() { return cursorState.progression(); }

    public double project(HunterGroundPoint player) { return cursorState.project(player); }

    public Double establishedTangent() { return cursorState.establishedTangent(); }

    public Double followedHeading() { return cursorState.followedHeading(); }

    public boolean offBranch() { return cursorState.offBranch(); }

    public long cursorCell() { return cursorState.cursorCell(); }

    public List<Long> cellsBetween(Long previous) { return cursorState.cellsBetween(previous); }

    public double tangentAt(String id, long cell) { return cursorState.tangentAt(id, cell); }

    public void orient(String id, long end) { cursorState.orient(id, end); }

    public List<Long> onward(int chunks) { return cursorState.onward(chunks); }

    List<Long> behind(int chunks) { return cursorState.behind(chunks); }

    Tip readTip(View view) { return head.readTip(view); }

    void reanchor(Branch branch) { cursorState.reanchor(branch); }

    void publishObservedFrontiers(View view, Branch branch, Tip tip) {
        List<Long> line = cursorState.directionValue(cursorState.engaged()) > 0 ? branch.line() : branch.line().reversed();
        int reach = Math.min(64, HunterTipReader.lobeReach(branch.width()) + 1);
        HunterEntryBand entry = new HunterEntryBand(view, line, branch.width());
        Set<Long> pending = new HashSet<>();
        for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
            if (Math.hypot(dx, dz) > reach) continue;
            long cell = HunterCell.key(HunterCell.x(tip.cell()) + dx, HunterCell.z(tip.cell()) + dz);
            if (geometry.index().owner(cell) != null || followed(cell, branch.width()) || !view.knowledge(cell).trail()
                || view.exclusions().forbidden(cell) || entry.contains(cell)) continue;
            pending.add(cell);
        }
        while (!pending.isEmpty()) {
            long anchor = pending.stream().mapToLong(Long::longValue).min().orElseThrow();
            Set<Long> component = HunterTrailSeed.component(anchor, new HunterTrailSeed.Reach(tip.cell(), reach), pending::contains);
            pending.removeAll(component);
            if (view.grid().frontier().values().stream().anyMatch(frontier -> component.contains(frontier.target()))) continue;
            long target = component.stream().max(Comparator.comparingDouble((Long cell) -> HunterPolyline.distance(tip.cell(), cell))
                .thenComparingLong(Long::longValue)).orElseThrow();
            double heading = Math.atan2(HunterCell.z(target) - HunterCell.z(tip.cell()), HunterCell.x(target) - HunterCell.x(tip.cell()));
            HunterTrailSeed.Fit fit = HunterTrailSeed.fit(component, heading);
            view.grid().putFrontier(new HunterFrontier("observed-trail:" + anchor, "", "", target,
                fit == null ? heading : fit.direction().sense(), 1, System.currentTimeMillis()));
        }
    }

    void logFront(View view, List<Long> line, int grown) {
        long cap = line.getLast();
        double tangent = HunterPolyline.tangent(line);
        if (!Double.isFinite(tangent)) return;
        int trail = 0, pending = 0, unknown = 0, other = 0, farthest = 0;
        for (int dx = -FRONT_SCAN_CHUNKS; dx <= FRONT_SCAN_CHUNKS; dx++) for (int dz = -FRONT_SCAN_CHUNKS; dz <= FRONT_SCAN_CHUNKS; dz++) {
            double along = dx * Math.cos(tangent) + dz * Math.sin(tangent);
            if (along <= 0) continue;
            switch (view.knowledge(HunterCell.key(HunterCell.x(cap) + dx, HunterCell.z(cap) + dz)).state()) {
                case TRAIL -> { trail++; farthest = Math.max(farthest, (int) Math.round(along)); }
                case PENDING -> pending++;
                case UNKNOWN -> unknown++;
                default -> other++;
            }
        }
        if (geometry.logTick() - tipFrontLoggedAt >= TIP_FRONT_LOG_TICKS) {
            tipFrontLoggedAt = geometry.logTick();
            geometry.log().accept("TIP_FRONT grown=" + grown + " trailAhead=" + trail + " farthestTrail=" + farthest
                + " pending=" + pending + " unknown=" + unknown + " other=" + other);
        }
    }

    void publishSearchExits(Branch parent, HunterTipSearch.Result search) {
        if (!parent.line().contains(search.split())) return;
        List<Port> ports = new ArrayList<>();
        ports.add(new Port(parent.id(), search.split()));
        int number = 0;
        for (List<Long> path : search.exits()) {
            List<Long> cells = new ArrayList<>(path);
            if (cells.size() < 2 || cells.getFirst() != search.split()) continue;
            if (cells.stream().skip(1).allMatch(cell -> followed(cell, parent.width()))) continue;
            String id = parent.id() + ":fork:" + search.split() + ":" + number++;
            Branch exit = new Branch(id, parent.id(), cells, parent.width());
            if (!geometry.isResident(exit.owner())) continue;
            if (!geometry.branchTable().containsKey(exit.id())) geometry.putBranch(exit);
            ports.add(new Port(exit.id(), search.split()));
        }
        if (ports.size() > 1) geometry.putJunction(new Junction("junction:" + search.split(), search.split(), ports));
    }

    public List<Long> oriented(Branch branch, long entrance) {
        return HunterPolyline.distance(branch.line().getFirst(), entrance) <= HunterPolyline.distance(branch.line().getLast(), entrance)
            ? branch.line() : branch.line().reversed();
    }

    List<Branch> exits(Tip tip, HunterTrailExclusions exclusions) {
        if (tip == null) return List.of();
        Set<String> connected = geometry.junctionsFor(cursorState.engaged()).stream().map(geometry.junctionTable()::get)
            .filter(junction -> junction.ports().stream().anyMatch(port -> port.branch().equals(cursorState.engaged()) && port.cell() == tip.cell()))
            .flatMap(junction -> junction.ports().stream()).map(Port::branch).collect(java.util.stream.Collectors.toSet());
        return connected.stream().filter(id -> !id.equals(cursorState.engaged())).map(geometry.branchTable()::get).filter(java.util.Objects::nonNull)
            .filter(branch -> {
                List<Long> line = oriented(branch, tip.cell());
                return line.size() > 1 && exclusions.allowedStep(tip.cell(), line.getFirst())
                    && exclusions.allowedStep(line.getFirst(), line.get(1)) && !exclusions.towardHighway(line)
                    && line.stream().skip(1).anyMatch(cell -> !followed(cell, branch.width()));
            }).toList();
    }

    Branch continuation(Tip tip, HunterTrailExclusions exclusions, double preferredHeading) {
        if (tip.rays().getFirst().open() && tip.rays().getFirst().cells().isEmpty()) return null;
        List<Branch> exits = exits(tip, exclusions);
        if (exits.isEmpty()) return null;
        double best = exits.stream().mapToDouble(branch -> deviation(tip, branch)).min().orElseThrow();
        return exits.stream().filter(branch -> deviation(tip, branch) <= best + Math.toRadians(2))
            .min(Comparator.comparingDouble(branch -> headingDeviation(branch, tip.cell(), preferredHeading))).orElseThrow();
    }

    private double headingDeviation(Branch branch, long entrance, double heading) {
        List<Long> line = oriented(branch, entrance);
        double tangent = HunterPolyline.tangent(line.subList(0, Math.min(LOCAL_TANGENT_CELLS, line.size())));
        return Math.abs(Math.IEEEremainder(tangent - heading, 2 * Math.PI));
    }

    private double deviation(Tip tip, Branch branch) {
        List<Long> line = oriented(branch, tip.cell());
        double tangent = HunterPolyline.tangent(line.subList(0, Math.min(LOCAL_TANGENT_CELLS, line.size())));
        return Math.abs(Math.IEEEremainder(tangent - tip.tangent(), 2 * Math.PI));
    }

    public void enter(Branch branch, long entrance, double heading) { cursorState.enter(branch, entrance, heading); }

    public void resume(String id, long entrance, double heading) { cursorState.resume(id, entrance, heading); }

    public void resumeEnd(String id, double heading) { cursorState.resumeEnd(id, heading); }

    boolean trailAhead() { return head.trailAhead(); }

    public boolean contains(long cell) { geometry.pathGraph().refresh(this); return geometry.pathGraph().contains(cell); }
    public HunterPathResult<List<Long>> path(long from, long to, LongPredicate forbidden) {
        geometry.pathGraph().refresh(this);
        return geometry.pathGraph().path(from, to, forbidden);
    }

    public Saved snapshot(long region) {
        List<Branch> local = geometry.index().window(HunterCell.x(region) * REGION_CHUNKS, HunterCell.z(region) * REGION_CHUNKS, REGION_CHUNKS).stream()
            .map(geometry.branchTable()::get).filter(branch -> branch != null && branch.owner() == region).toList();
        Map<String, Set<String>> intervals = new HashMap<>();
        Map<String, Double> positions = new HashMap<>();
        Map<String, Integer> orientation = new HashMap<>();
        for (Branch branch : local) {
            intervals.put(branch.id(), Set.copyOf(cursorState.coverage(branch.id())));
            positions.put(branch.id(), cursorState.positionValue(branch.id()));
            orientation.put(branch.id(), cursorState.directionValue(branch.id()));
        }
        Map<String, Long> queue = new LinkedHashMap<>();
        frontierOrder.forEach((id, ticket) -> {
            Branch branch = geometry.branchTable().get(id);
            if (branch != null && branch.owner() == region || frontierRegions.getOrDefault(id, Long.MIN_VALUE) == region) queue.put(id, ticket);
        });
        List<Junction> localJunctions = geometry.junctionsAt(region).stream().map(geometry.junctionTable()::get).toList();
        return new Saved(local, Map.copyOf(intervals), Map.copyOf(positions), Map.copyOf(orientation), Map.copyOf(queue), localJunctions,
            geometry.trace().snapshot(region), geometry.bits().of(local.stream().map(Branch::id).collect(java.util.stream.Collectors.toSet())));
    }

    public void install(Saved saved, long region) {
        geometry.installRegion(region);
        if (saved == null) return;
        for (Branch branch : saved.branches()) if (branch.owner() == region && !geometry.branchTable().containsKey(branch.id())) {
            List<Long> line = geometry.availableRun(branch.line(), cell -> true, branch.line().getFirst());
            if (line.size() >= 2) geometry.putBranch(new Branch(branch.id(), branch.parent(), line, branch.width()));
        }
        saved.covered().forEach((id, intervals) -> { if (geometry.branchTable().containsKey(id)) cursorState.restoreCoverage(id, intervals); });
        saved.cursors().forEach((id, cursor) -> {
            Branch branch = geometry.branchTable().get(id);
            if (branch != null) cursorState.restorePosition(id, Math.clamp(cursor, 0, branch.line().size() - 1));
        });
        saved.directions().forEach((id, direction) -> { if (geometry.branchTable().containsKey(id)) cursorState.restoreDirection(id, direction); });
        if (saved.frontierOrder() != null) saved.frontierOrder().forEach((id, ticket) -> {
            frontierOrder.putIfAbsent(id, ticket);
            frontierRegions.putIfAbsent(id, region);
        });
        nextFrontier = frontierOrder.values().stream().mapToLong(Long::longValue).max().orElse(nextFrontier);
        if (saved.junctions() != null) saved.junctions().forEach(geometry::putJunction);
        if (saved.bits() != null) saved.bits().forEach(bit -> { if (bit.path().size() >= 2 && geometry.branchTable().containsKey(bit.branch())) geometry.bits().put(bit); });
        geometry.trace().install(saved.traces(), region);
    }
    public void evict(long region) {
        Set<String> local = geometry.index().window(HunterCell.x(region) * REGION_CHUNKS, HunterCell.z(region) * REGION_CHUNKS, REGION_CHUNKS);
        for (String id : local) {
            Branch branch = geometry.branchTable().get(id);
            if (branch != null && branch.owner() == region && !id.equals(cursorState.engaged())) { geometry.removeGeometry(id); geometry.forgetBranch(id); }
        }
        for (String id : Set.copyOf(geometry.junctionsAt(region))) geometry.removeJunction(id);
        for (String id : frontierRegions.entrySet().stream().filter(entry -> entry.getValue() == region).map(Map.Entry::getKey).toList()) {
            frontierRegions.remove(id);
            frontierOrder.remove(id);
        }
        geometry.finishEviction(region);
    }

    public HunterRouteTrace trace() { return geometry.trace(); }

    boolean hasCursor(String id) { return cursorState.hasCursor(id); }
    void inheritCoverage(String id, String parent) { cursorState.inheritCoverage(id, parent); }
    void invalidatePrediction(String id) { head.invalidatePrediction(id); }
    void clearTipObservation(String id) { head.clearTipObservation(id); }
    void forgetCoverage(String id) { cursorState.forgetCoverage(id); }
    void forgetExtended(String id) { head.forgetExtended(id); }
    void forgetCursor(String id) { cursorState.forgetCursor(id); }
    void forgetFrontier(String id) { frontierOrder.remove(id); frontierRegions.remove(id); }
    void forgetEngagement(String id) { cursorState.forgetEngagement(id); }

    int direction(String id) { return cursorState.direction(id); }
    boolean hasDirection(String id) { return cursorState.hasDirection(id); }
    double cursorPosition() { return cursorState.cursorPosition(); }
    void positionCursor(double position) { cursorState.positionCursor(position); }
    void shiftBackwardExtension(List<Long> extension) { cursorState.shiftBackwardExtension(extension); }
}
