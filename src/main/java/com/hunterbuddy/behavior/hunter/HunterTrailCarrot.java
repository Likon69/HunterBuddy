package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleSupplier;
import java.util.function.Predicate;

final class HunterTrailCarrot {
    interface Terrain {
        boolean allowed(int cellX, int cellZ);

        boolean seen(int cellX, int cellZ);

        List<HunterGroundPoint> pathTo(HunterGroundPoint from, HunterGroundPoint goal);
    }

    record Goal(HunterGroundPoint point, double heading) {}

    private record Reach(double distance, Predicate<HunterGroundPoint> open) {}

    private static final double SAMPLE_STEP = 16;
    private static final int CELL_BLOCKS = 16;
    private final Terrain terrain;
    private final DoubleSupplier minimum;
    private List<HunterGroundPoint> lastValid = List.of();
    private boolean straight;
    private boolean unchecked;
    private boolean blockedAhead;

    HunterTrailCarrot(Terrain terrain, DoubleSupplier minimum) {
        this.terrain = terrain;
        this.minimum = minimum;
    }

    boolean straight() { return straight; }

    boolean unchecked() { return unchecked; }

    boolean blockedAhead() { return blockedAhead; }

    List<HunterGroundPoint> carrot(HunterGroundPoint from, double direction, double distance, HunterGroundPoint goal) {
        Reach reach = new Reach(distance, this::openAlongTrail);
        unchecked = false;
        blockedAhead = false;
        straight = openStraight(from, direction, distance, reach.open());
        if (straight) return remember(HunterCarrotPath.straight(from, direction, distance));
        List<HunterGroundPoint> ahead = reaching(forwardPath(from, new Goal(goal, direction), reach), from, reach);
        if (!ahead.isEmpty()) return remember(ahead);
        blockedAhead = true;
        return lastOrStraight(from, direction, reach);
    }

    List<HunterGroundPoint> toward(HunterGroundPoint from, Goal goal, double distance) {
        return through(from, goal, new Reach(distance, this::permitted));
    }

    private List<HunterGroundPoint> through(HunterGroundPoint from, Goal goal, Reach reach) {
        unchecked = false;
        List<HunterGroundPoint> path = forwardPath(from, goal, reach);
        List<HunterGroundPoint> carrot = reaching(path, from, reach);
        if (carrot.isEmpty()) carrot = reaching(withReturn(path, from, goal.heading(), reach), from, reach);
        return carrot.isEmpty() ? lastOrStraight(from, goal.heading(), reach) : remember(carrot);
    }

    private List<HunterGroundPoint> forwardPath(HunterGroundPoint from, Goal goal, Reach reach) {
        List<HunterGroundPoint> arrival = arrival(from, goal.point(), reach.open());
        HunterGroundPoint point = arrival.isEmpty() ? from : goal.point();
        double heading = arrival.isEmpty() ? goal.heading() : runHeading(arrival, goal.heading());
        return joined(arrival.isEmpty() ? List.of(from) : arrival, openRun(point, heading, reach));
    }

    private static double runHeading(List<HunterGroundPoint> arrival, double fallback) {
        if (arrival.size() < 2) return fallback;
        HunterGroundPoint last = arrival.getLast();
        HunterGroundPoint before = arrival.get(arrival.size() - 2);
        return last.distanceTo(before) == 0 ? fallback : Math.atan2(last.z() - before.z(), last.x() - before.x());
    }

    private List<HunterGroundPoint> arrival(HunterGroundPoint from, HunterGroundPoint point, Predicate<HunterGroundPoint> open) {
        double direction = Math.atan2(point.z() - from.z(), point.x() - from.x());
        straight = openStraight(from, direction, from.distanceTo(point), open);
        if (straight) return List.of(from, point);
        List<HunterGroundPoint> path = pathFrom(from, point);
        return path.size() > 1 ? path : List.of();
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

    private List<HunterGroundPoint> withReturn(List<HunterGroundPoint> through, HunterGroundPoint from, double heading, Reach reach) {
        List<HunterGroundPoint> back = new ArrayList<>(through);
        for (int i = through.size() - 2; i >= 0; i--) back.add(through.get(i));
        back.addAll(openRun(from, heading + Math.PI, reach));
        return back;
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

    private List<HunterGroundPoint> pathFrom(HunterGroundPoint from, HunterGroundPoint goal) {
        List<HunterGroundPoint> path = new ArrayList<>(List.of(from));
        path.addAll(terrain.pathTo(from, goal));
        return path;
    }

    private List<HunterGroundPoint> remember(List<HunterGroundPoint> carrot) {
        lastValid = carrot;
        return carrot;
    }
}
