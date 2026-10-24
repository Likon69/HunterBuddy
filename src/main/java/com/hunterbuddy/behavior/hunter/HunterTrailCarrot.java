package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleSupplier;

final class HunterTrailCarrot {
    interface Terrain {
        boolean allowed(int cellX, int cellZ);

        List<HunterGroundPoint> pathTo(HunterGroundPoint from, HunterGroundPoint goal);
    }

    record Goal(HunterGroundPoint point, double heading) {}

    private static final double SAMPLE_STEP = 16;
    private static final int CELL_BLOCKS = 16;
    private final Terrain terrain;
    private final DoubleSupplier minimum;
    private List<HunterGroundPoint> lastValid = List.of();
    private boolean straight;

    HunterTrailCarrot(Terrain terrain, DoubleSupplier minimum) {
        this.terrain = terrain;
        this.minimum = minimum;
    }

    boolean straight() { return straight; }

    List<HunterGroundPoint> carrot(HunterGroundPoint from, double direction, double distance, HunterGroundPoint goal) {
        straight = permittedStraight(from, direction, distance);
        if (straight) return remember(HunterCarrotPath.straight(from, direction, distance));
        List<HunterGroundPoint> path = HunterCarrotPath.upTo(pathFrom(from, goal), distance);
        if (!path.isEmpty()) return remember(path);
        return lastValid.isEmpty() ? HunterCarrotPath.straight(from, direction, distance) : lastValid;
    }

    List<HunterGroundPoint> toward(HunterGroundPoint from, Goal goal, double distance) {
        List<HunterGroundPoint> arrival = arrival(from, goal.point());
        if (arrival.isEmpty()) return lastOrStraight(from, goal.heading(), distance);
        List<HunterGroundPoint> through = joined(arrival, permittedRun(goal.point(), goal.heading(), distance));
        List<HunterGroundPoint> carrot = reaching(through, from, distance);
        if (carrot.isEmpty()) carrot = reaching(withReturn(through, from, goal.heading(), distance), from, distance);
        return carrot.isEmpty() ? lastOrStraight(from, goal.heading(), distance) : remember(carrot);
    }

    private List<HunterGroundPoint> arrival(HunterGroundPoint from, HunterGroundPoint point) {
        double direction = Math.atan2(point.z() - from.z(), point.x() - from.x());
        straight = permittedStraight(from, direction, from.distanceTo(point));
        if (straight) return List.of(from, point);
        List<HunterGroundPoint> path = pathFrom(from, point);
        return path.size() > 1 ? path : List.of();
    }

    private List<HunterGroundPoint> permittedRun(HunterGroundPoint origin, double heading, double distance) {
        List<HunterGroundPoint> run = new ArrayList<>();
        for (double step = SAMPLE_STEP; step <= distance; step += SAMPLE_STEP) {
            HunterGroundPoint point = new HunterGroundPoint(origin.x() + Math.cos(heading) * step, origin.z() + Math.sin(heading) * step);
            if (!permitted(point)) break;
            run.add(point);
        }
        return run;
    }

    private List<HunterGroundPoint> withReturn(List<HunterGroundPoint> through, HunterGroundPoint from, double heading, double distance) {
        List<HunterGroundPoint> back = new ArrayList<>(through);
        for (int i = through.size() - 2; i >= 0; i--) back.add(through.get(i));
        back.addAll(permittedRun(from, heading + Math.PI, distance));
        return back;
    }

    private List<HunterGroundPoint> reaching(List<HunterGroundPoint> path, HunterGroundPoint from, double distance) {
        double total = HunterCarrotPath.length(path);
        for (double length = distance; length <= total; length += SAMPLE_STEP) {
            List<HunterGroundPoint> carrot = HunterCarrotPath.upTo(path, length);
            if (!carrot.isEmpty() && valid(from, carrot.getLast())) return carrot;
        }
        return List.of();
    }

    private List<HunterGroundPoint> lastOrStraight(HunterGroundPoint from, double heading, double distance) {
        boolean reusable = !lastValid.isEmpty() && valid(from, lastValid.getLast());
        return reusable ? lastValid : HunterCarrotPath.straight(from, heading, distance);
    }

    private boolean valid(HunterGroundPoint from, HunterGroundPoint carrot) {
        return from.distanceTo(carrot) >= minimum.getAsDouble() && permitted(carrot);
    }

    private boolean permitted(HunterGroundPoint point) {
        return terrain.allowed((int) Math.floor(point.x() / CELL_BLOCKS), (int) Math.floor(point.z() / CELL_BLOCKS));
    }

    private static List<HunterGroundPoint> joined(List<HunterGroundPoint> first, List<HunterGroundPoint> second) {
        List<HunterGroundPoint> joined = new ArrayList<>(first);
        joined.addAll(second);
        return joined;
    }

    private boolean permittedStraight(HunterGroundPoint from, double direction, double distance) {
        for (double step = SAMPLE_STEP; step <= distance; step += SAMPLE_STEP) {
            int cellX = (int) Math.floor((from.x() + Math.cos(direction) * step) / CELL_BLOCKS);
            int cellZ = (int) Math.floor((from.z() + Math.sin(direction) * step) / CELL_BLOCKS);
            if (!terrain.allowed(cellX, cellZ)) return false;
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
