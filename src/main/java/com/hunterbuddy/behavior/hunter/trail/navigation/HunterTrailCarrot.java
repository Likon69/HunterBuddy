package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathReason;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathResult;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleSupplier;
import java.util.function.Predicate;

public final class HunterTrailCarrot {
    interface Terrain {
        boolean allowed(int cellX, int cellZ);

        boolean seen(int cellX, int cellZ);

        HunterPathResult<List<HunterGroundPoint>> pathTo(HunterGroundPoint from, HunterGroundPoint goal);

        boolean highway(int cellX, int cellZ);
    }

    public record Goal(HunterGroundPoint point, double heading) {}

    private record Reach(double distance, Predicate<HunterGroundPoint> open) {}

    private static final double SAMPLE_STEP = 16;
    private static final int CELL_BLOCKS = 16;
    private static final int MAX_POINT_ADVANCE_BLOCKS = 4 * CELL_BLOCKS;
    private static final double GOAL_ROUNDING_MARGIN = 2;
    private static final double GOAL_CELL_REACH = 12;
    private final Terrain terrain;
    private final DoubleSupplier minimum;
    private List<HunterGroundPoint> lastValid = List.of();
    private boolean straight;
    private boolean unchecked;
    private boolean blockedAhead;
    private boolean extended;

    public HunterTrailCarrot(Terrain terrain, DoubleSupplier minimum) {
        this.terrain = terrain;
        this.minimum = minimum;
    }

    public boolean straight() { return straight; }

    public boolean unchecked() { return unchecked; }

    public boolean blockedAhead() { return blockedAhead; }

    public boolean extended() { return extended; }

    public double threshold() { return minimum.getAsDouble() + GOAL_ROUNDING_MARGIN; }

    HunterPathResult<List<HunterGroundPoint>> carrot(HunterGroundPoint from, double direction, double distance, HunterGroundPoint goal) {
        Reach reach = new Reach(distance, this::openAlongTrail);
        unchecked = false;
        blockedAhead = false;
        straight = openStraight(from, direction, distance, reach.open());
        if (straight) return new HunterPathResult.Ready<>(remember(HunterCarrotPath.straight(from, direction, distance)));
        HunterPathResult<List<HunterGroundPoint>> path = forwardPath(from, new Goal(goal, direction), reach);
        if (path instanceof HunterPathResult.Pending<List<HunterGroundPoint>>) return path;
        List<HunterGroundPoint> ahead = reaching(path.require(), from, reach);
        if (!ahead.isEmpty()) return new HunterPathResult.Ready<>(remember(ahead));
        blockedAhead = true;
        return new HunterPathResult.Ready<>(lastOrStraight(from, direction, reach));
    }

    public HunterPathResult<List<HunterGroundPoint>> toward(HunterGroundPoint from, Goal goal, double distance) {
        return toward(from, goal, distance, List.of());
    }

    public HunterPathResult<List<HunterGroundPoint>> toward(HunterGroundPoint from, Goal goal, double distance, List<HunterGroundPoint> onward) {
        unchecked = false;
        blockedAhead = false;
        HunterPathResult<List<HunterGroundPoint>> arrival = arrival(from, goal.point(), this::permitted);
        if (!(arrival instanceof HunterPathResult.Ready<List<HunterGroundPoint>> ready)) return arrival;
        Reach reach = new Reach(distance, this::permitted);
        List<HunterGroundPoint> path = onward.isEmpty() ? ready.value() : joined(ready.value(), onward);
        List<HunterGroundPoint> carrot = reaching(path, from, reach);
        extended = carrot.isEmpty() || from.distanceTo(carrot.getLast()) < threshold();
        if (extended) carrot = path;
        if (entersHighway(goal))
            return new HunterPathResult.None<>(HunterPathReason.HIGHWAY);
        return new HunterPathResult.Ready<>(remember(carrot));
    }

    public static Goal oriented(HunterGroundPoint point, double pathHeading, HunterGroundPoint from) {
        double approach = Math.atan2(point.z() - from.z(), point.x() - from.x());
        return new Goal(point, Math.cos(pathHeading - approach) < 0 ? approach : pathHeading);
    }

    private HunterPathResult<List<HunterGroundPoint>> forwardPath(HunterGroundPoint from, Goal goal, Reach reach) {
        HunterPathResult<List<HunterGroundPoint>> arrival = arrival(from, goal.point(), reach.open());
        if (arrival instanceof HunterPathResult.None<List<HunterGroundPoint>>)
            return new HunterPathResult.Ready<>(joined(List.of(from), openRun(from, goal.heading(), reach)));
        return arrival.map(path -> joined(path, openRun(goal.point(), runHeading(path, goal.heading()), reach)));
    }

    private static double runHeading(List<HunterGroundPoint> arrival, double fallback) {
        if (arrival.size() < 2) return fallback;
        HunterGroundPoint last = arrival.getLast();
        HunterGroundPoint before = arrival.get(arrival.size() - 2);
        return last.distanceTo(before) == 0 ? fallback : Math.atan2(last.z() - before.z(), last.x() - before.x());
    }

    private HunterPathResult<List<HunterGroundPoint>> arrival(HunterGroundPoint from, HunterGroundPoint point, Predicate<HunterGroundPoint> open) {
        double direction = Math.atan2(point.z() - from.z(), point.x() - from.x());
        straight = openStraight(from, direction, from.distanceTo(point), open);
        if (straight) return new HunterPathResult.Ready<>(List.of(from, point));
        return pathFrom(from, point);
    }

    private List<HunterGroundPoint> openRun(HunterGroundPoint origin, double heading, Reach reach) {
        List<HunterGroundPoint> run = new ArrayList<>();
        for (double step = SAMPLE_STEP; step <= reach.distance(); step += SAMPLE_STEP) {
            HunterGroundPoint point = new HunterGroundPoint(origin.x() + Math.cos(heading) * step, origin.z() + Math.sin(heading) * step);
            if (!reach.open().test(point)) break;
            run.add(point);
        }
        return run;
    }

    public List<HunterGroundPoint> extendedToMinimumUnlessGoalNear(List<HunterGroundPoint> path, HunterGroundPoint from, HunterGroundPoint goal) {
        if (from.distanceTo(goal) >= minimum.getAsDouble() + GOAL_ROUNDING_MARGIN) return extendedToMinimum(path, from);
        return endsAtGoal(path, goal) ? path : joined(path, List.of(goal));
    }

    public static boolean endsWithin(List<HunterGroundPoint> path, HunterGroundPoint from, double range) {
        return path.getLast().distanceTo(from) <= range;
    }

    public static boolean endsAtGoal(List<HunterGroundPoint> path, HunterGroundPoint goal) {
        return path.getLast().distanceTo(goal) <= GOAL_CELL_REACH;
    }

    public List<HunterGroundPoint> extendedToMinimum(List<HunterGroundPoint> path, HunterGroundPoint from) {
        HunterGroundPoint last = path.getLast();
        if (path.size() < 2 || from.distanceTo(last) >= minimum.getAsDouble() + GOAL_ROUNDING_MARGIN) return path;
        Goal goal = new Goal(last, Math.atan2(last.z() - from.z(), last.x() - from.x()));
        if (entersHighway(goal)) return path;
        return joined(path, List.of(pointBeyond(goal, minimumExtension(goal, from))));
    }

    private double minimumExtension(Goal goal, HunterGroundPoint from) {
        double projection = (goal.point().x() - from.x()) * Math.cos(goal.heading())
            + (goal.point().z() - from.z()) * Math.sin(goal.heading());
        double minimumDistance = minimum.getAsDouble() + GOAL_ROUNDING_MARGIN;
        double separation = from.distanceTo(goal.point());
        return -projection + Math.sqrt(Math.max(0,
            projection * projection + minimumDistance * minimumDistance - separation * separation));
    }

    private static HunterGroundPoint pointBeyond(Goal goal, double extension) {
        return new HunterGroundPoint(goal.point().x() + Math.cos(goal.heading()) * extension,
            goal.point().z() + Math.sin(goal.heading()) * extension);
    }

    private boolean entersHighway(Goal goal) {
        for (double step = 0; step <= MAX_POINT_ADVANCE_BLOCKS; step += SAMPLE_STEP) {
            HunterGroundPoint point = new HunterGroundPoint(goal.point().x() + Math.cos(goal.heading()) * step,
                goal.point().z() + Math.sin(goal.heading()) * step);
            if (terrain.highway(cellX(point), cellZ(point))) return true;
        }
        return false;
    }

    private List<HunterGroundPoint> reaching(List<HunterGroundPoint> path, HunterGroundPoint from, Reach reach) {
        double total = HunterCarrotPath.length(path);
        List<HunterGroundPoint> beyond = firstBeyond(path, from, reach, total);
        return beyond.isEmpty() ? farthestWithin(path, from, reach, total) : beyond;
    }

    private List<HunterGroundPoint> firstBeyond(List<HunterGroundPoint> path, HunterGroundPoint from, Reach reach, double total) {
        for (double length = reach.distance(); length <= total; length += SAMPLE_STEP) {
            List<HunterGroundPoint> carrot = HunterCarrotPath.upTo(path, length);
            if (!carrot.isEmpty() && valid(from, carrot.getLast(), reach.open())) return carrot;
        }
        return List.of();
    }

    private List<HunterGroundPoint> farthestWithin(List<HunterGroundPoint> path, HunterGroundPoint from, Reach reach, double total) {
        for (double length = Math.min(total, reach.distance()); length > 0; length -= SAMPLE_STEP) {
            List<HunterGroundPoint> carrot = HunterCarrotPath.upTo(path, length);
            if (!carrot.isEmpty() && valid(from, carrot.getLast(), reach.open())) return carrot;
        }
        return List.of();
    }

    private List<HunterGroundPoint> lastOrStraight(HunterGroundPoint from, double heading, Reach reach) {
        boolean reusable = !lastValid.isEmpty() && ahead(from, lastValid.getLast(), heading) && valid(from, lastValid.getLast(), reach.open());
        unchecked = !reusable;
        return reusable ? lastValid : HunterCarrotPath.straight(from, heading, reach.distance());
    }

    private static boolean ahead(HunterGroundPoint from, HunterGroundPoint point, double heading) {
        return (point.x() - from.x()) * Math.cos(heading) + (point.z() - from.z()) * Math.sin(heading) > 0;
    }

    private boolean valid(HunterGroundPoint from, HunterGroundPoint carrot, Predicate<HunterGroundPoint> open) {
        return from.distanceTo(carrot) >= minimum.getAsDouble() && open.test(carrot);
    }

    private boolean permitted(HunterGroundPoint point) {
        return terrain.allowed(cellX(point), cellZ(point));
    }

    private boolean openAlongTrail(HunterGroundPoint point) {
        return !terrain.seen(cellX(point), cellZ(point)) || permitted(point);
    }

    private static int cellX(HunterGroundPoint point) { return (int) Math.floor(point.x() / CELL_BLOCKS); }

    private static int cellZ(HunterGroundPoint point) { return (int) Math.floor(point.z() / CELL_BLOCKS); }

    private static List<HunterGroundPoint> joined(List<HunterGroundPoint> first, List<HunterGroundPoint> second) {
        List<HunterGroundPoint> joined = new ArrayList<>(first);
        joined.addAll(second);
        return joined;
    }

    private boolean openStraight(HunterGroundPoint from, double direction, double distance, Predicate<HunterGroundPoint> open) {
        for (double step = SAMPLE_STEP; step <= distance; step += SAMPLE_STEP) {
            if (!open.test(new HunterGroundPoint(from.x() + Math.cos(direction) * step, from.z() + Math.sin(direction) * step))) return false;
        }
        return true;
    }

    private HunterPathResult<List<HunterGroundPoint>> pathFrom(HunterGroundPoint from, HunterGroundPoint goal) {
        return terrain.pathTo(from, goal).map(cells -> joined(List.of(from), cells));
    }

    private List<HunterGroundPoint> remember(List<HunterGroundPoint> carrot) {
        lastValid = carrot;
        return carrot;
    }
}
