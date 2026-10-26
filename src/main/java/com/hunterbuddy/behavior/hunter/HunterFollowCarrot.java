package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Sensors;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.util.math.BlockPos;

final class HunterFollowCarrot {
    private static final int CELL_BLOCKS = 16;
    private static final int CELL_CENTER = 8;
    private static final int KNOWN_LOOKAHEAD_CHUNKS = 256;
    private static final int MAX_CARROT_BLOCKS = 400;
    private static final int CHORD_SAMPLE_BLOCKS = 4;
    private static final double FRONT_BLOCKS = 128;
    private static final double MIN_FRONT_BLOCKS = 64;
    private static final int MAX_EXTENSION_STEPS = 16;
    private static final double FRONT_DEVIATION = Math.toRadians(60);
    private static final int VIEW_CHUNKS = 12;
    private static final double[] TURNS = {0, Math.PI / 4, -Math.PI / 4, Math.PI / 2, -Math.PI / 2};
    private static final double MAX_TURN = Math.PI / 2 + 1e-9;
    private final HunterRoute route;

    HunterFollowCarrot(HunterRoute route) { this.route = route; }

    HunterFollowGoal path(Sensors sensors) {
        HunterModernTrail follower = route.modernTrail;
        HunterMapView view = follower == null ? null : follower.view();
        HunterGrid grid = route.runtime.regions().grid();
        if (view != null && grid != null) {
            List<Long> ahead = view.flightLine(KNOWN_LOOKAHEAD_CHUNKS);
            HunterGroundPoint from = new HunterGroundPoint(sensors.x(), sensors.z());
            List<HunterGroundPoint> known = ahead.isEmpty() ? List.of(from) : along(ahead, sensors);
            double reach = from.distanceTo(known.getLast());
            double heading = heading(known, view);
            Front front = reach < FRONT_BLOCKS && view.branches().isEmpty() ? front(ahead, view, grid, sensors) : null;
            if (front != null && from.distanceTo(front.point()) > Math.max(MIN_FRONT_BLOCKS, reach)) {
                known = List.of(from, front.point());
                heading = front.heading();
            }
            if (known.size() > 1) return new HunterFollowGoal(HunterGoalSource.AHEAD, view.closed() ? known : beyond(known, heading, grid));
            if (view.closed()) {
                List<Long> back = grid.trailMap.behind(KNOWN_LOOKAHEAD_CHUNKS);
                if (back.size() > 1) return new HunterFollowGoal(HunterGoalSource.BACKTRACK, along(back.subList(1, back.size()), sensors));
                HunterGroundPoint end = view.cap() == null ? new HunterGroundPoint(sensors.x(), sensors.z()) : center(view.cap());
                return new HunterFollowGoal(HunterGoalSource.BRANCH, List.of(new HunterGroundPoint(sensors.x(), sensors.z()), end));
            }
        }
        BlockPos target = follower == null ? route.target : follower.advanceUnseen(sensors, route.lastKnown);
        if (target == null) target = route.target;
        if (target == null) {
            double heading = follower == null ? route.heading : follower.steadyHeading();
            target = BlockPos.ofFloored(sensors.x() + Math.cos(heading) * 96, Math.max(64, sensors.feetY()),
                sensors.z() + Math.sin(heading) * 96);
        }
        return new HunterFollowGoal(HunterGoalSource.END_SURVEY, List.of(new HunterGroundPoint(sensors.x(), sensors.z()),
            new HunterGroundPoint(target.getX() + .5, target.getZ() + .5)));
    }

    List<HunterGroundPoint> along(List<Long> cells, Sensors sensors) {
        HunterGroundPoint from = new HunterGroundPoint(sensors.x(), sensors.z());
        List<HunterGroundPoint> points = new ArrayList<>();
        points.add(from);
        int chosen = 1;
        double along = 0;
        double maximum = Math.min(MAX_CARROT_BLOCKS, route.trailFlightDistance());
        for (long cell : cells) {
            HunterGroundPoint point = center(cell);
            if (points.size() > 1) along += points.getLast().distanceTo(point);
            if (along > maximum && points.size() > 1) break;
            points.add(point);
            if (onTrail(from, point, sensors)) chosen = points.size() - 1;
        }
        return List.copyOf(points.subList(0, chosen + 1));
    }

    private record Front(HunterGroundPoint point, double heading) {}

    private double heading(List<HunterGroundPoint> path, HunterMapView view) {
        if (path.size() >= 3) {
            HunterGroundPoint a = path.get(path.size() - 2), b = path.getLast();
            return Math.atan2(b.z() - a.z(), b.x() - a.x());
        }
        return Double.isFinite(view.averageHeading()) ? view.averageHeading() : route.modernTrail.steadyHeading();
    }

    private Front front(List<Long> ahead, HunterMapView view, HunterGrid grid, Sensors sensors) {
        HunterGroundPoint from = new HunterGroundPoint(sensors.x(), sensors.z());
        double heading = Double.isFinite(view.averageHeading()) ? view.averageHeading() : route.modernTrail.steadyHeading();
        int x = sensors.feetX() >> 4, z = sensors.feetZ() >> 4;
        HunterTrailExclusions exclusions = route.trailExclusions();
        Deque<Long> open = new ArrayDeque<>(ahead);
        if (open.isEmpty() && view.cap() != null && usable(view.cap(), grid, exclusions, from)) open.add(view.cap());
        Set<Long> seen = new HashSet<>(open);
        Map<Long, Long> parent = new HashMap<>();
        long best = 0;
        double bestDistance = 0;
        while (!open.isEmpty()) {
            long cell = open.poll();
            HunterGroundPoint point = center(cell);
            double distance = from.distanceTo(point);
            double angle = Math.atan2(point.z() - from.z(), point.x() - from.x());
            if (distance > bestDistance && Math.abs(Math.IEEEremainder(angle - heading, 2 * Math.PI)) <= FRONT_DEVIATION) {
                best = cell;
                bestDistance = distance;
            }
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                long next = HunterCell.key(HunterCell.x(cell) + dx, HunterCell.z(cell) + dz);
                if (Math.abs(HunterCell.x(next) - x) > VIEW_CHUNKS || Math.abs(HunterCell.z(next) - z) > VIEW_CHUNKS || !seen.add(next)) continue;
                if (exclusions.allowedStep(cell, next) && usable(next, grid, exclusions, from)) {
                    parent.put(next, cell);
                    open.add(next);
                }
            }
        }
        if (bestDistance == 0) return null;
        Long previous = parent.get(best);
        HunterGroundPoint point = center(best);
        double local = previous == null ? heading : Math.atan2(point.z() - center(previous).z(), point.x() - center(previous).x());
        return new Front(point, local);
    }

    private boolean usable(long cell, HunterGrid grid, HunterTrailExclusions exclusions, HunterGroundPoint from) {
        return !exclusions.forbidden(cell) && route.navigation.knowledge(grid, route.dimension(), cell).trail()
            && !flown(cell, grid, from);
    }

    private boolean flown(long cell, HunterGrid grid, HunterGroundPoint from) {
        double width = grid.trailMap.width();
        return from.distanceTo(center(cell)) > (width / 2 + 1) * CELL_BLOCKS && grid.trailMap.followed(cell, width);
    }

    private record Step(HunterGroundPoint point, double direction) {}

    private List<HunterGroundPoint> beyond(List<HunterGroundPoint> path, double heading, HunterGrid grid) {
        HunterGroundPoint from = path.getFirst(), goal = path.getLast();
        if (from.distanceTo(goal) >= FRONT_BLOCKS) return path;
        List<HunterGroundPoint> extended = new ArrayList<>(path);
        double direction = heading;
        for (int step = 0; step < MAX_EXTENSION_STEPS && from.distanceTo(goal) < FRONT_BLOCKS; step++) {
            Step next = step(from, goal, direction, heading, grid);
            if (next == null) break;
            goal = next.point();
            direction = next.direction();
            extended.add(goal);
        }
        return List.copyOf(extended);
    }

    private Step step(HunterGroundPoint from, HunterGroundPoint goal, double direction, double heading, HunterGrid grid) {
        HunterTrailExclusions exclusions = route.trailExclusions();
        for (double turn : TURNS) {
            double candidate = direction + turn;
            if (Math.abs(Math.IEEEremainder(candidate - heading, 2 * Math.PI)) > MAX_TURN) continue;
            HunterGroundPoint next = new HunterGroundPoint(goal.x() + Math.cos(candidate) * CELL_BLOCKS, goal.z() + Math.sin(candidate) * CELL_BLOCKS);
            if (from.distanceTo(next) <= from.distanceTo(goal)) continue;
            long cell = HunterCell.key((int) Math.floor(next.x() / CELL_BLOCKS), (int) Math.floor(next.z() / CELL_BLOCKS));
            if (exclusions.forbidden(cell) || flown(cell, grid, from)) continue;
            HunterCellKnowledge knowledge = route.navigation.knowledge(grid, route.dimension(), cell);
            if (knowledge.trail() || turn == 0 && knowledge.open()) return new Step(next, candidate);
        }
        return null;
    }

    private boolean onTrail(HunterGroundPoint from, HunterGroundPoint to, Sensors sensors) {
        HunterGrid grid = route.runtime.regions().grid();
        int steps = Math.max(1, (int) Math.ceil(from.distanceTo(to) / CHORD_SAMPLE_BLOCKS));
        int entered = -1;
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            BlockPos point = BlockPos.ofFloored(from.x() + (to.x() - from.x()) * t, sensors.feetY(),
                from.z() + (to.z() - from.z()) * t);
            if (!route.world.loaded(point)) return false;
            long cell = HunterCell.key(point.getX() >> 4, point.getZ() >> 4);
            if (route.navigation.knowledge(grid, route.dimension(), cell).trail()) entered = i;
            else if (entered >= 0) return false;
        }
        return entered >= 0;
    }

    private static HunterGroundPoint center(long cell) {
        return new HunterGroundPoint(HunterCell.x(cell) * (double) CELL_BLOCKS + CELL_CENTER,
            HunterCell.z(cell) * (double) CELL_BLOCKS + CELL_CENTER);
    }
}
