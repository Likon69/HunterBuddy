package com.hunterbuddy.behavior.hunter.trail.map;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.following.HunterBranchProgress;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap.Branch;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap.Junction;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

final class HunterTrailCursor {
    private static final int LOCAL_WINDOW = 4;

    private final Map<String, Set<String>> covered = new HashMap<>();

    private final Map<String, Double> cursors = new HashMap<>();

    private final Map<String, Integer> directions = new HashMap<>();

    private HunterGroundPoint player;

    private HunterGroundPoint previousPlayer;

    private double traveledSinceProjection;

    private boolean offBranch;

    private double crossingAngle = Math.PI / 2;

    private String refusedPair = "";

    private String engaged;

    void crossingAngle(double degrees) { crossingAngle = Math.toRadians(degrees); }

    long cursorCell(Branch branch) {
        int index = Math.clamp((int) Math.round(cursors.getOrDefault(branch.id(), 0.0)), 0, branch.line().size() - 1);
        return branch.line().get(index);
    }

    void remapCursor(Branch previous, Branch branch) {
        if (previous == null || !cursors.containsKey(previous.id())) return;
        double prior = cursors.get(previous.id());
        HunterGroundPoint anchor = HunterPolyline.at(previous.line(), prior);
        double baseline = boundedProjection(branch, anchor, prior, traveledSinceProjection + 2);
        double projected = boundedProjection(branch, branch.id().equals(engaged) && player != null ? player : anchor,
            baseline, traveledSinceProjection + 2);
        int direction = directions.getOrDefault(branch.id(), 1);
        double cursor = direction > 0 ? Math.max(baseline, projected) : Math.min(baseline, projected);
        cursors.put(branch.id(), Math.clamp(cursor, 0, branch.line().size() - 1));
    }

    private double boundedProjection(Branch branch, HunterGroundPoint point, double cursor, double reach) {
        int direction = directions.getOrDefault(branch.id(), 1);
        int low = direction > 0 ? Math.max(0, (int) Math.floor(cursor)) : Math.max(0, (int) Math.floor(cursor - reach));
        int high = direction > 0 ? Math.min(branch.line().size() - 2, (int) Math.ceil(cursor + reach))
            : Math.min(branch.line().size() - 2, (int) Math.ceil(cursor));
        double best = Double.POSITIVE_INFINITY, result = cursor;
        for (int i = low; i <= high; i++) {
            long a = branch.line().get(i), b = branch.line().get(i + 1);
            double dx = HunterCell.x(b) - HunterCell.x(a), dz = HunterCell.z(b) - HunterCell.z(a);
            double square = dx * dx + dz * dz;
            double t = square == 0 ? 0 : Math.clamp(((point.x() - HunterCell.x(a) - .5) * dx
                + (point.z() - HunterCell.z(a) - .5) * dz) / square, 0, 1);
            double distance = Math.hypot(point.x() - HunterCell.x(a) - .5 - t * dx,
                point.z() - HunterCell.z(a) - .5 - t * dz);
            double at = i + t;
            if (direction > 0 && (at < cursor || at > cursor + reach) || direction < 0 && (at > cursor || at < cursor - reach)) continue;
            if (distance < best) { best = distance; result = at; }
        }
        return result;
    }

    private void setEngaged(String id) {
        engaged = id;
        refusedPair = "";
        for (String stale : geometry.outsideResidentRegions()) {
            long owner = geometry.branchTable().get(stale).owner();
            geometry.removeGeometry(stale);
            geometry.forgetBranch(stale);
            geometry.discardDirtyRegion(owner);
        }
    }

    Branch engage(HunterGroundPoint player, double heading) {
        this.player = player;
        if (engaged != null && cursors.containsKey(engaged) && directions.containsKey(engaged)) return geometry.branchTable().get(engaged);
        Branch branch = engaged != null ? geometry.branchTable().get(engaged) : nearest(player);
        if (branch == null) return null;
        setEngaged(branch.id());
        int index = closest(branch.line(), player);
        cursors.putIfAbsent(engaged, (double) index);
        double tangent = localTangent(branch, index);
        if (directions.putIfAbsent(engaged, Math.cos(tangent - heading) >= 0 ? 1 : -1) == null) head.invalidatePrediction(engaged);
        return branch;
    }

    boolean covers(HunterGroundPoint player) { return nearest(player) != null; }

    boolean under(HunterGroundPoint player) {
        Branch branch = nearest(player);
        return branch != null && HunterPolyline.project(branch.line(), player).distance() <= branch.width() / 2;
    }

    Long nearestCell(HunterGroundPoint point) {
        Branch branch = nearest(point);
        return branch == null ? null : branch.line().get(closest(branch.line(), point));
    }

    private Branch nearest(HunterGroundPoint player) {
        return geometry.index().window((int) player.x(), (int) player.z(), LOCAL_WINDOW).stream()
            .map(geometry.branchTable()::get).filter(java.util.Objects::nonNull)
            .filter(candidate -> candidate.line().stream().anyMatch(cell -> distance(player, cell) <= LOCAL_WINDOW))
            .min(Comparator.comparingDouble(candidate -> candidate.line().stream().mapToDouble(cell -> distance(player, cell)).min().orElseThrow())).orElse(null);
    }

    Branch nearest(HunterGroundPoint point, int radius) {
        return geometry.branchTable().values().stream()
            .filter(candidate -> HunterPolyline.project(candidate.line(), point).distance() <= radius)
            .min(Comparator.comparingDouble((Branch candidate) -> HunterPolyline.project(candidate.line(), point).distance())
                .thenComparing(Branch::id)).orElse(null);
    }

    Branch seed(List<Long> line, double width, HunterGroundPoint player) {
        List<Long> run = geometry.availableRun(line, cell -> true, line.get(closest(line, player)));
        if (run.size() < 2) return null;
        Branch branch = new Branch(UUID.randomUUID().toString(), null, run, width);
        if (!geometry.isResident(branch.owner())) return null;
        geometry.putBranch(branch);
        setEngaged(branch.id());
        cursors.put(engaged, (double) closest(run, player));
        directions.put(engaged, 1);
        return branch;
    }

    private static int closest(List<Long> line, HunterGroundPoint player) {
        int index = 0;
        for (int i = 1; i < line.size(); i++) if (distance(player, line.get(i)) < distance(player, line.get(index))) index = i;
        return index;
    }

    private static double localTangent(Branch branch, int index) {
        int first = Math.max(0, index - LOCAL_WINDOW);
        int last = Math.min(branch.line().size(), index + LOCAL_WINDOW + 1);
        return HunterPolyline.tangent(branch.line().subList(first, last));
    }

    void select(String id, long entrance, double heading) {
        if (id == null || !geometry.branchTable().containsKey(id)) return;
        enter(geometry.branchTable().get(id), entrance, heading);
    }

    void release() {
        if (engaged != null) geometry.log().accept("MAP_ENGAGED_RELEASED branch=" + engaged + " by=" + StackWalker.getInstance().walk(frames ->
            frames.skip(1).limit(3).map(frame -> frame.getClassName().substring(frame.getClassName().lastIndexOf('.') + 1) + "." + frame.getMethodName() + ":" + frame.getLineNumber())
                .collect(java.util.stream.Collectors.joining("<"))));
        setEngaged(null); previousPlayer = null; traveledSinceProjection = 0; offBranch = false;
    }

    String engaged() { return engaged; }

    List<Long> courseLine() {
        Branch branch = geometry.branchTable().get(engaged);
        if (branch == null) return List.of();
        return directions.getOrDefault(engaged, 1) > 0 ? branch.line() : branch.line().reversed();
    }

    double travelHeading() { return geometry.trace().heading(); }

    double settledHeading() { return geometry.trace().settledHeading(); }

    double width() { Branch branch = geometry.branchTable().get(engaged); return branch == null ? 1 : branch.width(); }

    boolean followed(long cell, double width) { return geometry.trace().followed(cell, width / 2); }

    double cursor() { Branch branch = geometry.branchTable().get(engaged); return branch == null ? 0 : abscissa(branch, cursors.getOrDefault(engaged, 0.0)); }

    double tangent() {
        Branch branch = geometry.branchTable().get(engaged);
        return branch == null ? Double.NaN : localTangent(branch, (int) Math.round(cursors.getOrDefault(engaged, 0.0)))
            + (directions.getOrDefault(engaged, 1) < 0 ? Math.PI : 0);
    }

    HunterBranchProgress progression() {
        Branch branch = geometry.branchTable().get(engaged);
        if (branch == null || branch.line().size() < 2 || !directions.containsKey(engaged)) return null;
        int sense = directions.get(engaged);
        double cursor = cursors.getOrDefault(engaged, 0.0);
        List<Long> oriented = sense > 0 ? branch.line() : branch.line().reversed();
        return new HunterBranchProgress(oriented, sense > 0 ? cursor : branch.line().size() - 1 - cursor, branch.width() / 2);
    }

    private static double abscissa(Branch branch, double cursor) {
        double length = 0;
        int last = Math.min(branch.line().size() - 1, (int) cursor);
        for (int i = 1; i <= last; i++) length += HunterPolyline.distance(branch.line().get(i - 1), branch.line().get(i));
        if (last + 1 < branch.line().size()) length += (cursor - last) * HunterPolyline.distance(branch.line().get(last), branch.line().get(last + 1));
        return length * 16;
    }

    double project(HunterGroundPoint player) {
        this.player = player;
        if (previousPlayer != null) traveledSinceProjection += previousPlayer.distanceTo(player);
        previousPlayer = player;
        Branch branch = geometry.branchTable().get(engaged);
        if (branch == null || branch.line().size() < 2) return 0;
        double old = cursors.getOrDefault(engaged, 0.0);
        double cursor = boundedProjection(branch, player, old, Math.max(2, traveledSinceProjection + 2));
        traveledSinceProjection = 0;
        offBranch = HunterPolyline.at(branch.line(), cursor).distanceTo(player) > branch.width() / 2 + 2;
        if (offBranch) return rejoin(branch, player, cursor);
        cursors.put(engaged, cursor);
        return gain(branch, old, cursor);
    }

    private double rejoin(Branch branch, HunterGroundPoint player, double cursor) {
        double ahead = boundedProjection(branch, player, cursor, branch.line().size());
        boolean inside = HunterPolyline.at(branch.line(), ahead).distanceTo(player) <= branch.width() / 2;
        cursors.put(engaged, inside ? ahead : cursor);
        offBranch = !inside;
        if (offBranch) handOff(player);
        return 0;
    }

    private void handOff(HunterGroundPoint player) {
        Branch under = nearest(player);
        if (under == null || under.id().equals(engaged)) return;
        if (HunterPolyline.project(under.line(), player).distance() > under.width() / 2) return;
        Branch from = geometry.branchTable().get(engaged);
        long entrance = under.line().get(closest(under.line(), player));
        if (crossesFollowed(from, under, entrance)) return;
        if (cursors.containsKey(under.id()) && directions.containsKey(under.id())) resume(under.id(), entrance, geometry.trace().heading());
        else enter(under, entrance, geometry.trace().heading());
        offBranch = false;
        refusedPair = "";
        logHandOff(from, under, entrance);
    }

    Double establishedTangent() {
        Branch branch = geometry.branchTable().get(engaged);
        Set<Long> added = head.extendedCells(engaged);
        if (branch == null || added == null || offBranch) return null;
        int at = (int) Math.round(cursors.getOrDefault(engaged, 0.0));
        if (at - LOCAL_WINDOW < 0 || at + LOCAL_WINDOW >= branch.line().size()) return null;
        for (int index = at - LOCAL_WINDOW; index <= at + LOCAL_WINDOW; index++) if (!added.contains(branch.line().get(index))) return null;
        double tangent = tangent();
        return Double.isFinite(tangent) ? tangent : null;
    }

    Double followedHeading() {
        double heading = geometry.trace().settledHeading();
        return Double.isFinite(heading) ? heading : null;
    }

    private boolean crossesFollowed(Branch from, Branch under, long entrance) {
        Double heading = followedHeading();
        if (from == null || heading == null || !head.trailAhead()) return false;
        double tangent = localTangent(under, closest(under.line(), HunterPolyline.point(entrance)));
        boolean joined = geometry.junctionTable().values().stream().anyMatch(junction -> touches(junction, from.id()) && touches(junction, under.id()));
        double angle = Math.abs(Math.IEEEremainder(tangent - heading, Math.PI));
        boolean refused = !joined && angle >= crossingAngle;
        if (refused && !refusedPair.equals(from.id() + ">" + under.id())) {
            refusedPair = from.id() + ">" + under.id();
            geometry.log().accept("HANDOFF_REFUSED from=" + from.id() + " to=" + under.id() + " angle=" + Math.round(Math.toDegrees(angle)));
        }
        return refused;
    }

    private void logHandOff(Branch from, Branch to, long entrance) {
        Set<Long> common = new HashSet<>(from.line());
        common.retainAll(to.line());
        String junction = geometry.junctionTable().values().stream().filter(candidate -> touches(candidate, from.id()) && touches(candidate, to.id()))
            .map(Junction::id).findFirst().orElse("none");
        geometry.log().accept("MAP_HANDOFF from=" + from.id() + " to=" + to.id() + " entrance=" + HunterCell.x(entrance) + "," + HunterCell.z(entrance)
            + " fromParent=" + from.parent() + " toParent=" + to.parent() + " shared=" + common.size() + " junction=" + junction);
    }

    private static boolean touches(Junction junction, String branch) {
        return junction.ports().stream().anyMatch(port -> port.branch().equals(branch));
    }

    private double gain(Branch branch, double old, double cursor) {
        Set<String> intervals = covered.computeIfAbsent(engaged, key -> new HashSet<>());
        double gain = 0;
        int from = (int) Math.ceil(Math.min(old, cursor) * 16);
        int to = (int) Math.floor(Math.max(old, cursor) * 16);
        for (int i = from; i < to; i++) if (intervals.add(interval(branch, i))) gain += (abscissa(branch, (i + 1) / 16.0) - abscissa(branch, i / 16.0));
        return gain;
    }

    boolean offBranch() { return offBranch; }

    private static String interval(Branch branch, int interval) {
        int edge = interval / 16;
        long a = branch.line().get(edge);
        long b = branch.line().get(edge + 1);
        int fraction = interval % 16;
        return Math.min(a, b) + ":" + Math.max(a, b) + ":" + (a <= b ? fraction : 15 - fraction);
    }

    private int cursorAt(Branch branch) { return Math.clamp((int) Math.round(cursors.getOrDefault(engaged, 0.0)), 0, branch.line().size() - 1); }

    long cursorCell() { Branch branch = geometry.branchTable().get(engaged); return branch == null ? 0 : branch.line().get(cursorAt(branch)); }

    List<Long> cellsBetween(Long previous) {
        Branch branch = geometry.branchTable().get(engaged);
        if (branch == null) return List.of();
        int current = cursorAt(branch);
        int from = previous == null ? -1 : branch.line().indexOf(previous);
        if (from < 0) from = current;
        return branch.line().subList(Math.min(from, current), Math.max(from, current) + 1);
    }

    double tangentAt(String id, long cell) {
        Branch branch = geometry.branchTable().get(id);
        return branch == null ? Double.NaN : localTangent(branch, closest(branch.line(), HunterPolyline.point(cell)));
    }

    void orient(String id, long end) {
        Branch branch = geometry.branchTable().get(id);
        if (branch == null) return;
        Integer before = directions.get(id);
        if (player != null && (!id.equals(engaged) || !directions.containsKey(id))) enter(branch, branch.line().get(closest(branch.line(), player)), 0);
        boolean forward = HunterFrontPath.cellsApart(end, branch.line().getLast()) <= HunterFrontPath.cellsApart(end, branch.line().getFirst());
        directions.put(id, forward ? 1 : -1);
        head.invalidatePrediction(id);
        noteDirection(id, "orient", before);
    }

    private void noteDirection(String id, String by, Integer before) {
        Integer after = directions.get(id);
        if (!Objects.equals(before, after))
            geometry.log().accept("DIRECTION_SET branch=" + id.substring(0, Math.min(8, id.length())) + " by=" + by + " before=" + (before == null ? "none" : before) + " after=" + after);
    }

    List<Long> onward(int chunks) {
        Branch branch = geometry.branchTable().get(engaged);
        if (branch == null || !directions.containsKey(engaged)) return List.of();
        int step = directions.getOrDefault(engaged, 1);
        int index = Math.clamp((int) (step > 0 ? Math.ceil(cursors.getOrDefault(engaged, 0.0)) : Math.floor(cursors.getOrDefault(engaged, 0.0))), 0, branch.line().size() - 1);
        List<Long> line = new ArrayList<>();
        for (int i = index; i >= 0 && i < branch.line().size() && line.size() <= chunks; i += step) line.add(branch.line().get(i));
        return List.copyOf(line);
    }

    List<Long> behind(int chunks) {
        Branch branch = geometry.branchTable().get(engaged);
        if (branch == null) return List.of();
        int step = -directions.getOrDefault(engaged, 1);
        int at = Math.clamp((int) Math.round(cursors.getOrDefault(engaged, 0.0)), 0, branch.line().size() - 1);
        List<Long> line = new ArrayList<>();
        for (int i = at; i >= 0 && i < branch.line().size() && line.size() <= chunks; i += step) line.add(branch.line().get(i));
        return List.copyOf(line);
    }

    void reanchor(Branch branch) {
        if (player == null) return;
        double old = cursors.getOrDefault(engaged, 0.0);
        double cursor = boundedProjection(branch, player, old, branch.line().size());
        if (HunterPolyline.at(branch.line(), cursor).distanceTo(player) > branch.width() / 2 + 2) return;
        gain(branch, old, cursor);
        cursors.put(engaged, cursor);
    }

    void enter(Branch branch, long entrance, double heading) {
        if (branch == null) return;
        if (branch.id().equals(engaged) && directions.containsKey(engaged)) return;
        setEngaged(branch.id());
        int at = closest(branch.line(), HunterPolyline.point(entrance));
        directions.put(engaged, Math.cos(localTangent(branch, at) - heading) >= 0 ? 1 : -1);
        head.invalidatePrediction(engaged);
        cursors.put(engaged, (double) at);
    }

    void resume(String id, long entrance, double heading) {
        Branch branch = geometry.branch(id);
        if (branch == null) return;
        Double cursor = cursors.get(id);
        Integer direction = directions.get(id);
        enter(branch, entrance, heading);
        if (direction != null) directions.put(id, direction);
        if (cursor != null) cursors.put(id, Math.clamp(cursor, 0, branch.line().size() - 1));
        noteDirection(id, "resume", direction);
    }

    void resumeEnd(String id, double heading) {
        Branch branch = geometry.branch(id);
        if (branch == null) return;
        setEngaged(id);
        int at = branch.line().size() - 1;
        int direction = directions.computeIfAbsent(id, key -> Math.cos(localTangent(branch, at) - heading) >= 0 ? 1 : -1);
        cursors.put(id, direction > 0 ? (double) branch.line().size() - 1 : 0.0);
        head.invalidatePrediction(id);
    }

    private static double distance(HunterGroundPoint point, long cell) { return Math.hypot(point.x() - HunterCell.x(cell) - .5, point.z() - HunterCell.z(cell) - .5); }

    boolean hasCursor(String id) { return cursors.containsKey(id); }

    void inheritCoverage(String id, String parent) { covered.put(id, new HashSet<>(covered.getOrDefault(parent, Set.of()))); }

    void forgetCoverage(String id) { covered.remove(id); }

    void forgetCursor(String id) { cursors.remove(id); directions.remove(id); }

    void forgetEngagement(String id) { if (id.equals(engaged)) engaged = null; }

    int direction(String id) { return directions.getOrDefault(id, 1); }

    boolean hasDirection(String id) { return directions.containsKey(id); }

    double cursorPosition() { return cursors.getOrDefault(engaged, 0.0); }

    void positionCursor(double position) { cursors.put(engaged, position); }

    void shiftBackwardExtension(List<Long> extension) { cursors.computeIfPresent(engaged, (id, cursor) -> cursor + extension.size()); }

    private final HunterTrailGraph geometry;
    private final HunterTrailHead head;

    HunterTrailCursor(HunterTrailGraph geometry, HunterTrailHead head) {
        this.geometry = geometry;
        this.head = head;
    }

    Integer directionValue(String id) { return directions.getOrDefault(id, 1); }
    Double positionValue(String id) { return cursors.getOrDefault(id, 0.0); }
    Set<String> coverage(String id) { return Collections.unmodifiableSet(covered.getOrDefault(id, Set.of())); }
    void restoreCoverage(String id, Set<String> intervals) { covered.computeIfAbsent(id, key -> new HashSet<>()).addAll(intervals); }
    void restorePosition(String id, double position) { cursors.putIfAbsent(id, position); }
    void restoreDirection(String id, Integer direction) { directions.putIfAbsent(id, direction); }

}
