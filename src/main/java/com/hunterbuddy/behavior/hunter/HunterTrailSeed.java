package com.hunterbuddy.behavior.hunter;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.LongPredicate;
import java.util.function.ToIntFunction;

final class HunterTrailSeed {
    private static final int SAMPLE_LIMIT = 96;
    private static final int MIN_LINE_CELLS = 2;
    private static final int CONTINUATION_DIVISOR = 2;

    record Reach(long origin, int radius) {}
    record Direction(double axis, double sense) {}
    record Fit(List<Long> line, double width, Direction direction, int cells) {}

    private HunterTrailSeed() {}

    static LongPredicate corridor(long origin, double heading, double halfWidth) {
        return cell -> {
            double dx = HunterCell.x(cell) - HunterCell.x(origin);
            double dz = HunterCell.z(cell) - HunterCell.z(origin);
            return dx * Math.cos(heading) + dz * Math.sin(heading) >= 0 && Math.abs(dz * Math.cos(heading) - dx * Math.sin(heading)) <= halfWidth;
        };
    }

    static boolean apart(double axis, double heading, double angle) {
        return Math.abs(Math.IEEEremainder(axis - heading, Math.PI)) >= angle;
    }

    static boolean reachesAhead(Set<Long> cells, Reach reach) {
        return cells.stream().anyMatch(cell -> HunterPolyline.distance(cell, reach.origin()) >= reach.radius() / CONTINUATION_DIVISOR);
    }

    static Set<Long> component(long center, Reach reach, LongPredicate trail) {
        Set<Long> found = new HashSet<>();
        Deque<Long> pending = new ArrayDeque<>();
        found.add(center);
        pending.add(center);
        while (!pending.isEmpty()) {
            long cell = pending.remove();
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                long next = HunterCell.key(HunterCell.x(cell) + dx, HunterCell.z(cell) + dz);
                if (HunterPolyline.distance(next, reach.origin()) > reach.radius() || !trail.test(next) || !found.add(next)) continue;
                pending.add(next);
            }
        }
        return found;
    }

    static Fit fit(Set<Long> cells, double look) {
        return fit(cells, look, false);
    }

    static Fit fit(Set<Long> cells, double look, boolean aligned) {
        boolean vertical = extent(cells, HunterCell::z) > extent(cells, HunterCell::x);
        double axis = aligned ? look : HunterPolyline.axis(sample(cells), vertical);
        double sense = Math.IEEEremainder(!aligned && Math.cos(axis - look) < 0 ? axis + Math.PI : axis, 2 * Math.PI);
        double cosine = Math.cos(sense);
        double sine = Math.sin(sense);
        double offset = HunterLineFit.median(cells.stream().map(cell -> HunterCell.z(cell) * cosine - HunterCell.x(cell) * sine).toList());
        double low = Double.POSITIVE_INFINITY;
        double high = Double.NEGATIVE_INFINITY;
        for (long cell : cells) {
            double along = HunterCell.x(cell) * cosine + HunterCell.z(cell) * sine;
            low = Math.min(low, along);
            high = Math.max(high, along);
        }
        List<Long> line = new ArrayList<>();
        for (double along = Math.floor(low); along <= Math.ceil(high); along++) {
            long cell = HunterCell.key((int) Math.round(along * cosine - offset * sine), (int) Math.round(along * sine + offset * cosine));
            if (line.isEmpty() || line.getLast() != cell) line.add(cell);
        }
        if (line.size() < MIN_LINE_CELLS) return null;
        return new Fit(List.copyOf(line), Math.max(1, cells.size() / (double) line.size()), new Direction(axis, sense), cells.size());
    }

    private static List<Long> sample(Set<Long> cells) {
        List<Long> ordered = cells.stream().sorted().toList();
        int stride = Math.max(1, (int) Math.ceil(ordered.size() / (double) SAMPLE_LIMIT));
        List<Long> sample = new ArrayList<>();
        for (int i = 0; i < ordered.size(); i += stride) sample.add(ordered.get(i));
        return sample;
    }

    private static int extent(Set<Long> cells, ToIntFunction<Long> axis) {
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        for (long cell : cells) {
            low = Math.min(low, axis.applyAsInt(cell));
            high = Math.max(high, axis.applyAsInt(cell));
        }
        return high - low;
    }
}
