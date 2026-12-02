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
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailExclusions;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterTopologyResult;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.LongPredicate;
import java.util.function.UnaryOperator;

public final class HunterTrailMap {
    private final HunterTrailGraph geometry = new HunterTrailGraph(this);
    private final HunterTrailHead head = new HunterTrailHead(geometry, this);
    private final HunterTrailCursor cursorState = head.cursorState();
    private final HunterTrailFrontiers frontiers = new HunterTrailFrontiers(geometry, cursorState);
    private final HunterTrailSnapshot regional = new HunterTrailSnapshot(geometry, cursorState, frontiers);

    public static final int REENGAGE_TICKS = 40;
    private static final int CHAIN_LIMIT = 64;

    public void residentRegions(Set<Long> regions) { geometry.residentRegions(regions); }
    public long revision() { return geometry.revision(); }
    public Branch branch(String id) { return geometry.branch(id); }
    public void logger(Consumer<String> sink, long tick) { geometry.logger(sink, tick); }
    public void crossingAngle(double degrees) { cursorState.crossingAngle(degrees); }
    public Set<Long> dirtyRegions() { return geometry.dirtyRegions(); }

    public void enqueue(HunterFrontier frontier) { frontiers.enqueue(frontier); }

    public long order(String id) { return frontiers.order(id); }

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
    public String continuedFrom(String id) { return cursorState.continuedFrom(id); }

    public static boolean leadsTo(String from, String lead, UnaryOperator<String> continuedFrom) {
        String branch = from;
        for (int step = 0; step <= CHAIN_LIMIT && branch != null; step++) {
            if (branch.equals(lead)) return true;
            branch = continuedFrom.apply(branch);
        }
        return false;
    }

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
    void publishObservedFrontiers(View view, Branch branch, Tip tip) { frontiers.publishObservedFrontiers(view, branch, tip); }

    void logFront(View view, List<Long> line, int grown) { frontiers.logFront(view, line, grown); }

    void publishSearchExits(Branch parent, HunterTipSearch.Result search) { frontiers.publishSearchExits(parent, search); }

    public List<Long> oriented(Branch branch, long entrance) { return frontiers.oriented(branch, entrance); }

    List<Branch> exits(Tip tip, HunterTrailExclusions exclusions) { return frontiers.exits(tip, exclusions); }

    Branch continuation(Tip tip, HunterTrailExclusions exclusions, double preferredHeading) { return frontiers.continuation(tip, exclusions, preferredHeading); }

    public void enter(Branch branch, long entrance, double heading) { cursorState.enter(branch, entrance, heading); }

    public void resume(String id, long entrance, double heading) { cursorState.resume(id, entrance, heading); }

    public void resumeEnd(String id, double heading) { cursorState.resumeEnd(id, heading); }

    boolean trailAhead() { return head.trailAhead(); }

    public boolean contains(long cell) { geometry.pathGraph().refresh(this); return geometry.pathGraph().contains(cell); }
    public HunterPathResult<List<Long>> path(long from, long to, LongPredicate forbidden) {
        geometry.pathGraph().refresh(this);
        return geometry.pathGraph().path(from, to, forbidden);
    }

    public Saved snapshot(long region) { return regional.snapshot(region); }

    public void install(Saved saved, long region) { regional.install(saved, region); }

    public void evict(long region) { regional.evict(region); }

    public HunterRouteTrace trace() { return geometry.trace(); }

    boolean hasCursor(String id) { return cursorState.hasCursor(id); }
    void inheritCoverage(String id, String parent) { cursorState.inheritCoverage(id, parent); }
    void invalidatePrediction(String id) { head.invalidatePrediction(id); }
    void clearTipObservation(String id) { head.clearTipObservation(id); }
    void forgetCoverage(String id) { cursorState.forgetCoverage(id); }
    void forgetExtended(String id) { head.forgetExtended(id); }
    void forgetCursor(String id) { cursorState.forgetCursor(id); }
    void forgetFrontier(String id) { frontiers.forgetFrontier(id); }
    void forgetEngagement(String id) { cursorState.forgetEngagement(id); }

    int direction(String id) { return cursorState.direction(id); }
    boolean hasDirection(String id) { return cursorState.hasDirection(id); }
    double cursorPosition() { return cursorState.cursorPosition(); }
    void positionCursor(double position) { cursorState.positionCursor(position); }
    void shiftBackwardExtension(List<Long> extension) { cursorState.shiftBackwardExtension(extension); }
}
