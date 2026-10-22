package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import net.minecraft.util.math.BlockPos;

final class HunterKnownPaths {
    private static final int FIELD_CELLS = 65_536;
    private static final double DIAGONAL = Math.sqrt(2);
    private static final double HIGHWAY_COST = 8;
    private final HunterNavigation navigation;
    private final HunterHighways highways = new HunterHighways();
    private final DoubleSupplier highwayTolerance;
    private final Consumer<String> log;
    private final Map<Long, Double> costs = new HashMap<>();
    private final Map<Long, Long> parents = new HashMap<>();
    private final Map<Long, ChunkEra> eras = new HashMap<>();
    private final Set<Long> settled = new HashSet<>();
    private final PriorityQueue<Step> open = new PriorityQueue<>(Comparator.comparingDouble(Step::cost));
    private HunterGrid grid;
    private HunterDimension dimension;
    private long start;
    private Travel travel;

    HunterKnownPaths(HunterNavigation navigation, DoubleSupplier highwayTolerance, Consumer<String> log) {
        this.navigation = navigation;
        this.highwayTolerance = highwayTolerance;
        this.log = log;
    }

    boolean straight(HunterGrid grid, HunterDimension dimension, double x, double z, long target) {
        return navigation.knownLine(grid, dimension, x, z, target);
    }

    double fieldLength(HunterGrid grid, HunterDimension dimension, double x, double z, long target) {
        if (grid == null) return Double.POSITIVE_INFINITY;
        reach(grid, dimension, HunterCell.key((int) Math.floor(x), (int) Math.floor(z)), target);
        return settled.contains(target) ? costs.get(target) : Double.POSITIVE_INFINITY;
    }

    Travel travel(HunterGrid grid, HunterDimension dimension, double x, double z, long target) {
        if (travel != null && travel.target == target && travel.dimension == dimension) return travel;
        if (straight(grid, dimension, x, z, target)) {
            travel = new Travel(target, dimension, List.of(target), Math.hypot(HunterCell.x(target) + .5 - x, HunterCell.z(target) + .5 - z), true, 1);
            return travel;
        }
        double length = fieldLength(grid, dimension, x, z, target);
        if (!Double.isFinite(length)) {
            travel = null;
            return null;
        }
        List<Long> cells = new ArrayList<>();
        for (Long cell = target; cell != null && cell != start; cell = parents.get(cell)) cells.add(cell);
        Collections.reverse(cells);
        travel = new Travel(target, dimension, List.copyOf(cells), length, false, segments(grid, dimension, x, z, cells));
        return travel;
    }

    Travel current() { return travel; }

    void forget() { travel = null; }

    String blocked() { return settled.size() >= FIELD_CELLS ? "budget" : "unknown"; }

    long waypoint(HunterGrid grid, double x, double z, BlockPos feet, HunterTuning tuning) {
        Travel current = travel;
        while (current.index + 1 < current.cells.size() && navigation.knownLine(grid, current.dimension, x, z, current.cells.get(current.index + 1))
            && !navigation.publicLeg(current.dimension, feet, navigation.point(current.cells.get(current.index + 1), feet.getY()), tuning)) current.index++;
        while (current.index > 0 && !navigation.knownLine(grid, current.dimension, x, z, current.cells.get(current.index))) current.index--;
        return current.cells.get(current.index);
    }

    double highwayClearance(Travel current) {
        return current.cells.stream().mapToDouble(cell -> highways.distance(current.dimension, cell)).min().orElse(Double.POSITIVE_INFINITY);
    }

    private int segments(HunterGrid grid, HunterDimension dimension, double x, double z, List<Long> cells) {
        int count = 0;
        int index = -1;
        double fromX = x;
        double fromZ = z;
        while (index + 1 < cells.size()) {
            int next = index + 1;
            while (next + 1 < cells.size() && navigation.knownLine(grid, dimension, fromX, fromZ, cells.get(next + 1))) next++;
            count++;
            index = next;
            fromX = HunterCell.x(cells.get(index)) + .5;
            fromZ = HunterCell.z(cells.get(index)) + .5;
        }
        return count;
    }

    private void reach(HunterGrid grid, HunterDimension dimension, long from, long target) {
        if (this.grid != grid || this.dimension != dimension || start != from || costs.isEmpty()) restart(grid, dimension, from);
        if (settled.contains(target) || open.isEmpty() || settled.size() >= FIELD_CELLS) return;
        long began = System.nanoTime();
        while (!settled.contains(target) && !open.isEmpty() && settled.size() < FIELD_CELLS) expand(open.poll());
        log.accept("KNOWN_FIELD cells=" + settled.size() + " settled=" + settled.contains(target)
            + " ms=" + Math.round((System.nanoTime() - began) / 100_000.0) / 10.0);
    }

    private void restart(HunterGrid grid, HunterDimension dimension, long from) {
        this.grid = grid;
        this.dimension = dimension;
        start = from;
        costs.clear();
        parents.clear();
        eras.clear();
        settled.clear();
        open.clear();
        costs.put(from, 0.0);
        open.add(new Step(from, 0));
    }

    private void expand(Step step) {
        if (!settled.add(step.cell)) return;
        int x = HunterCell.x(step.cell);
        int z = HunterCell.z(step.cell);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (dx == 0 && dz == 0) continue;
            long next = HunterCell.key(x + dx, z + dz);
            if (settled.contains(next) || era(next) == ChunkEra.UNSEEN) continue;
            double cost = step.cost + (dx != 0 && dz != 0 ? DIAGONAL : 1)
                * (highways.distance(dimension, next) <= highwayTolerance.getAsDouble() ? HIGHWAY_COST : 1);
            if (cost >= costs.getOrDefault(next, Double.POSITIVE_INFINITY)) continue;
            costs.put(next, cost);
            parents.put(next, step.cell);
            open.add(new Step(next, cost));
        }
    }

    private ChunkEra era(long cell) {
        return eras.computeIfAbsent(cell, key -> navigation.era(grid, dimension, HunterCell.x(key), HunterCell.z(key)));
    }

    private record Step(long cell, double cost) {}

    static final class Travel {
        final long target;
        final HunterDimension dimension;
        final List<Long> cells;
        final double length;
        final boolean straight;
        final int segments;
        private int index;

        private Travel(long target, HunterDimension dimension, List<Long> cells, double length, boolean straight, int segments) {
            this.target = target;
            this.dimension = dimension;
            this.cells = cells;
            this.length = length;
            this.straight = straight;
            this.segments = segments;
        }
    }
}
