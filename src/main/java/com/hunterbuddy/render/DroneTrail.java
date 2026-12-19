package com.hunterbuddy.render;

import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.function.Predicate;
import net.minecraft.world.phys.Vec3;

public final class DroneTrail {
    private static final double MIN_STEP = 0.3;
    private static final double MAX_LENGTH = 12.0;
    private static final int MIN_POINTS = 2;

    private final ArrayDeque<Vec3> points = new ArrayDeque<>();

    public void clear() {
        points.clear();
    }

    public boolean usable() {
        return points.size() >= MIN_POINTS;
    }

    public void record(Vec3 focus) {
        if (!points.isEmpty() && points.peekLast().distanceTo(focus) <= MIN_STEP) return;

        points.addLast(focus);
        while (points.size() > MIN_POINTS && length() > MAX_LENGTH) points.removeFirst();
    }

    public Vec3 farthest(Vec3 focus) {
        Vec3 best = focus;
        for (Vec3 point : points) {
            if (point.distanceToSqr(focus) > best.distanceToSqr(focus)) best = point;
        }
        return best;
    }

    public Vec3 atLeast(Vec3 focus, double straightDistance, Predicate<Vec3> accepted) {
        Iterator<Vec3> newestFirst = points.descendingIterator();

        while (newestFirst.hasNext()) {
            Vec3 point = newestFirst.next();
            if (point.distanceTo(focus) >= straightDistance && accepted.test(point)) return point;
        }

        return null;
    }

    private double length() {
        double total = 0.0;
        Vec3 previous = null;
        for (Vec3 point : points) {
            if (previous != null) total += previous.distanceTo(point);
            previous = point;
        }
        return total;
    }
}
