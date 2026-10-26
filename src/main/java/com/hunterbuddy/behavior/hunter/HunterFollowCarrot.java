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
    private static final int[][] DIRECTIONS = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};
    private static final int[] TURNS = {0, 1, -1, 2, -2};
    private static final int MAX_TURN = 2;
    private final HunterRoute route;

    HunterFollowCarrot(HunterRoute route) { this.route = route; }

    HunterFollowGoal path(Sensors sensors) {
        HunterModernTrail follower = route.modernTrail;
        HunterMapView view = follower == null ? null : follower.view();
        HunterGrid grid = route.runtime.regions().grid();
        if (view != null && grid != null) {
            HunterGroundPoint from = new HunterGroundPoint(sensors.x(), sensors.z());
            List<HunterGroundPoint> ahead = pursue(trailAhead(view, grid, sensors, from), from, grid, view.hasVisibleContinuation());
            if (ahead != null) return new HunterFollowGoal(HunterGoalSource.AHEAD, ahead);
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

    private List<Long> trailAhead(HunterMapView view, HunterGrid grid, Sensors sensors, HunterGroundPoint from) {
        double forward = forward(view);
        List<Long> cells = view.flightLine(KNOWN_LOOKAHEAD_CHUNKS);
        double reach = cells.isEmpty() ? 0 : from.distanceTo(center(cells.getLast()));
        if (reach < FRONT_BLOCKS && view.branches().isEmpty()) {
            List<Long> found = front(cells, view, grid, sensors, forward);
            if (!found.isEmpty() && from.distanceTo(center(found.getLast())) > reach) cells = found;
        }
        if (cells.isEmpty() || view.closed()) return cells;
        List<Long> extended = new ArrayList<>(cells);
        extend(extended, from, heading(cells, forward), forward, grid);
        return extended;
    }

    private List<HunterGroundPoint> pursue(List<Long> cells, HunterGroundPoint from, HunterGrid grid, boolean visible) {
        HunterTrailExclusions exclusions = route.trailExclusions();
        double maximum = Math.min(MAX_CARROT_BLOCKS, route.trailFlightDistance());
        List<HunterGroundPoint> points = new ArrayList<>(List.of(from));
        double along = 0;
        int end = 0, farthest = 0, last = 0;
        for (long cell : cells) {
            HunterGroundPoint point = center(cell);
            if (points.size() > 1) along += points.getLast().distanceTo(point);
            if (along > maximum && points.size() > 1) break;
            points.add(point);
            last = points.size() - 1;
            if (from.distanceTo(point) < MIN_FRONT_BLOCKS) continue;
            farthest = last;
            if (clearChord(from, point, grid, exclusions)) end = last;
        }
        if (end == 0 && route.nativeMode()) end = farthest;
        if (end == 0 && visible) end = last;
        return end == 0 ? null : List.copyOf(points.subList(0, end + 1));
    }

    private double forward(HunterMapView view) {
        return Double.isFinite(view.averageHeading()) ? view.averageHeading() : route.modernTrail.steadyHeading();
    }

    private static double heading(List<Long> cells, double forward) {
        if (cells.size() < 2) return forward;
        HunterGroundPoint a = center(cells.get(cells.size() - 2)), b = center(cells.getLast());
        return Math.atan2(b.z() - a.z(), b.x() - a.x());
    }

    private List<Long> front(List<Long> ahead, HunterMapView view, HunterGrid grid, Sensors sensors, double forward) {
        HunterGroundPoint from = new HunterGroundPoint(sensors.x(), sensors.z());
        int x = sensors.feetX() >> 4, z = sensors.feetZ() >> 4;
        HunterTrailExclusions exclusions = route.trailExclusions();
        Deque<Long> open = new ArrayDeque<>(ahead);
        if (open.isEmpty() && view.cap() != null && usable(view.cap(), grid, exclusions, from, forward)) open.add(view.cap());
        Set<Long> seen = new HashSet<>(open);
        Map<Long, Long> parent = new HashMap<>();
        Long best = null;
        double bestDistance = 0;
        while (!open.isEmpty()) {
            long cell = open.poll();
            HunterGroundPoint point = center(cell);
            double distance = from.distanceTo(point);
            double angle = Math.atan2(point.z() - from.z(), point.x() - from.x());
            if (distance > bestDistance && Math.abs(Math.IEEEremainder(angle - forward, 2 * Math.PI)) <= FRONT_DEVIATION) {
                best = cell;
                bestDistance = distance;
            }
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                long next = HunterCell.key(HunterCell.x(cell) + dx, HunterCell.z(cell) + dz);
                if (Math.abs(HunterCell.x(next) - x) > VIEW_CHUNKS || Math.abs(HunterCell.z(next) - z) > VIEW_CHUNKS || !seen.add(next)) continue;
                if (exclusions.allowedStep(cell, next) && usable(next, grid, exclusions, from, forward)) {
                    parent.put(next, cell);
                    open.add(next);
                }
            }
        }
        List<Long> chain = new ArrayList<>();
        for (Long cell = best; cell != null; cell = parent.get(cell)) chain.add(cell);
        return chain.reversed();
    }

    private boolean usable(long cell, HunterGrid grid, HunterTrailExclusions exclusions, HunterGroundPoint from, double forward) {
        return !exclusions.forbidden(cell) && route.navigation.knowledge(grid, route.dimension(), cell).trail()
            && !flown(cell, grid, from, forward);
    }

    private boolean flown(long cell, HunterGrid grid, HunterGroundPoint from, double forward) {
        double width = grid.trailMap.width();
        HunterGroundPoint point = center(cell);
        boolean aheadOfPlayer = from.distanceTo(point) <= (width / 2 + 1) * CELL_BLOCKS
            && (point.x() - from.x()) * Math.cos(forward) + (point.z() - from.z()) * Math.sin(forward) > 0;
        return !aheadOfPlayer && grid.trailMap.followed(cell, width);
    }

    private void extend(List<Long> cells, HunterGroundPoint from, double heading, double forward, HunterGrid grid) {
        HunterTrailExclusions exclusions = route.trailExclusions();
        int base = Math.floorMod((int) Math.round(heading / (Math.PI / 4)), DIRECTIONS.length);
        int direction = base;
        Set<Long> used = new HashSet<>(cells);
        for (int step = 0; step < MAX_EXTENSION_STEPS && from.distanceTo(center(cells.getLast())) < FRONT_BLOCKS; step++) {
            direction = step(cells.getLast(), direction, base, from, forward, grid, exclusions, used);
            if (direction < 0) return;
            long next = neighbor(cells.getLast(), direction);
            used.add(next);
            cells.add(next);
        }
    }

    private int step(long cell, int direction, int base, HunterGroundPoint from, double forward, HunterGrid grid,
                     HunterTrailExclusions exclusions, Set<Long> used) {
        int sign = offset(direction, base) > 0 ? -1 : 1;
        int unseen = -1;
        for (int turn : TURNS) {
            int candidate = Math.floorMod(direction + sign * turn, DIRECTIONS.length);
            if (Math.abs(offset(candidate, base)) > MAX_TURN) continue;
            long next = neighbor(cell, candidate);
            if (used.contains(next) || !exclusions.allowedStep(cell, next) || exclusions.forbidden(next) || flown(next, grid, from, forward)) continue;
            HunterCellKnowledge knowledge = route.navigation.knowledge(grid, route.dimension(), next);
            if (knowledge.trail()) return candidate;
            if (turn == 0 && knowledge.open()) unseen = candidate;
        }
        return unseen;
    }

    private static int offset(int direction, int base) { return Math.floorMod(direction - base + 4, DIRECTIONS.length) - 4; }

    private static long neighbor(long cell, int direction) {
        return HunterCell.key(HunterCell.x(cell) + DIRECTIONS[direction][0], HunterCell.z(cell) + DIRECTIONS[direction][1]);
    }

    private boolean clearChord(HunterGroundPoint from, HunterGroundPoint to, HunterGrid grid, HunterTrailExclusions exclusions) {
        int steps = Math.max(1, (int) Math.ceil(from.distanceTo(to) / CHORD_SAMPLE_BLOCKS));
        boolean entered = false;
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            long cell = HunterCell.key((int) Math.floor((from.x() + (to.x() - from.x()) * t) / CELL_BLOCKS),
                (int) Math.floor((from.z() + (to.z() - from.z()) * t) / CELL_BLOCKS));
            HunterCellKnowledge knowledge = route.navigation.knowledge(grid, route.dimension(), cell);
            if (!exclusions.forbidden(cell) && (knowledge.trail() || knowledge.open())) entered = true;
            else if (entered) return false;
        }
        return entered;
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
