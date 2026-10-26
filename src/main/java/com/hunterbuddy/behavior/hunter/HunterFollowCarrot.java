package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Sensors;
import java.util.ArrayList;
import java.util.List;

final class HunterFollowCarrot {
    private static final int CELL_BLOCKS = 16;
    private static final int CELL_CENTER = 8;
    private static final int GOAL_MARGIN = 2;
    private static final int KNOWN_LOOKAHEAD_CHUNKS = 256;
    private final HunterRoute route;
    private List<HunterGroundPoint> committed = List.of();
    private HunterViewEnd committedEnd;
    private List<Long> extensionCells = List.of();

    List<Long> extension() { return extensionCells; }

    HunterFollowCarrot(HunterRoute route) { this.route = route; }

    HunterPathResult<List<HunterGroundPoint>> path(Sensors sensors) {
        HunterGroundPoint from = new HunterGroundPoint(sensors.x(), sensors.z());
        HunterGrid grid = route.runtime.regions().grid();
        if (grid == null || grid.trailMap.branch(grid.trailMap.engaged()) == null) return new HunterPathResult.Pending<>();
        HunterModernTrail follower = route.modernTrail;
        HunterMapView view = follower == null ? null : follower.view();
        if (view != null && view.state() == HunterMapView.EndState.CORRIDOR) return new HunterPathResult.None<>(HunterPathReason.HIGHWAY);
        double minimum = route.settings.decimal("native-min-carrot") + GOAL_MARGIN;
        double distance = Math.max(route.trailFlightDistance(), minimum + HunterPredictionAdvance.MAX_BLOCKS);
        HunterViewEnd end = grid == null ? null : grid.trailMap.prediction();
        if (follower != null && follower.advancingUnseen()) end = follower.unseenOrigin(route.lastKnown);
        if (end == null) return new HunterPathResult.Pending<>();
        if (follower != null && follower.advancingUnseen() && end.equals(committedEnd) && !committed.isEmpty()
            && from.distanceTo(committed.getLast()) >= minimum) return new HunterPathResult.Ready<>(committed);
        HunterTrailExclusions exclusions = route.trailExclusions();
        List<Long> known = grid == null || follower != null && follower.advancingUnseen() ? List.of()
            : grid.trailMap.onward(Math.max(KNOWN_LOOKAHEAD_CHUNKS, (int) Math.ceil(distance / CELL_BLOCKS) + 2));
        List<Long> permitted = exclusions.permitted(known);
        List<HunterGroundPoint> points = new ArrayList<>();
        points.add(from);
        for (long cell : permitted) points.add(center(cell));
        double knownLength = HunterCarrotPath.length(points);
        for (double length = distance; length <= knownLength; length += CELL_BLOCKS) {
            List<HunterGroundPoint> selected = HunterCarrotPath.upTo(points, length);
            if (from.distanceTo(selected.getLast()) >= minimum) return remember(selected, end, minimum);
        }
        if (knownLength >= distance && from.distanceTo(points.getLast()) >= minimum) return remember(points, end, minimum);
        if (known.size() != permitted.size()) return new HunterPathResult.None<>(HunterPathReason.HIGHWAY);
        if (view != null && view.closed()) return remember(points, end, minimum);
        if (!known.isEmpty() && known.getLast() != end.cap()) return new HunterPathResult.Pending<>();
        HunterGroundPoint cap = center(end.cap());
        if (points.size() == 1 || follower != null && follower.advancingUnseen()) {
            double along = (from.x() - cap.x()) * Math.cos(end.direction()) + (from.z() - cap.z()) * Math.sin(end.direction());
            if (along < 0) points.add(cap);
        }
        HunterGroundPoint base = points.getLast();
        double projection = (base.x() - from.x()) * Math.cos(end.direction()) + (base.z() - from.z()) * Math.sin(end.direction());
        double separation = from.distanceTo(base);
        double extension = Math.max(distance - HunterCarrotPath.length(points), -projection + Math.sqrt(Math.max(0,
            projection * projection + minimum * minimum - separation * separation)));
        HunterGroundPoint goal = new HunterGroundPoint(base.x() + Math.cos(end.direction()) * extension,
            base.z() + Math.sin(end.direction()) * extension);
        long previous = cell(base);
        int samples = Math.max(1, (int) Math.ceil(extension / CELL_BLOCKS));
        for (int i = 1; i <= samples; i++) {
            double step = extension * i / samples;
            long next = cell(new HunterGroundPoint(base.x() + Math.cos(end.direction()) * step, base.z() + Math.sin(end.direction()) * step));
            if (!exclusions.allowedStep(previous, next)) return new HunterPathResult.None<>(HunterPathReason.HIGHWAY);
            previous = next;
        }
        points.add(goal);
        HunterPathResult<List<HunterGroundPoint>> result = remember(points, end, minimum);
        if (result instanceof HunterPathResult.Ready<List<HunterGroundPoint>>) extensionCells = List.of(end.cap(), cell(goal));
        return result;
    }

    private HunterPathResult<List<HunterGroundPoint>> remember(List<HunterGroundPoint> points, HunterViewEnd end, double minimum) {
        if (points.size() < 2 || points.getFirst().distanceTo(points.getLast()) < minimum) return new HunterPathResult.Pending<>();
        extensionCells = List.of();
        committed = List.copyOf(points);
        committedEnd = end;
        return new HunterPathResult.Ready<>(committed);
    }

    private static HunterGroundPoint center(long cell) { return new HunterGroundPoint(HunterCell.x(cell) * (double) CELL_BLOCKS + CELL_CENTER, HunterCell.z(cell) * (double) CELL_BLOCKS + CELL_CENTER); }
    private static long cell(HunterGroundPoint point) { return HunterCell.key((int) Math.floor(point.x() / CELL_BLOCKS), (int) Math.floor(point.z() / CELL_BLOCKS)); }
}
