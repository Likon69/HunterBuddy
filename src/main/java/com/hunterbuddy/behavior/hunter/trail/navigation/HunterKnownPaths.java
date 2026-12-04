package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathQuery;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathReason;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathResult;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import net.minecraft.util.math.BlockPos;

public final class HunterKnownPaths {
    private static final int FIELD_CELLS = 65_536;
    private static final int TICK_CELLS = 2048;
    private static final int RESTARTS_ALLOWED = 2;

    public static int maxFieldTicks() { return (FIELD_CELLS / TICK_CELLS + 1) * (RESTARTS_ALLOWED + 1); }
    private static final double DIAGONAL = Math.sqrt(2);
    private static final double REACH = Math.sqrt(2) / 2;
    private static final double HIGHWAY_COST = 8;
    private static final byte UNSEEN = 1;
    private static final byte OPEN = 2;
    private static final byte NEAR_HIGHWAY = 3;
    private final HunterNavigation navigation;
    private final HunterHighways highways = new HunterHighways();
    private final DoubleSupplier highwayTolerance;
    private final IntSupplier radius;
    private final IntSupplier fieldAge;
    private final LongSupplier clockTick;
    private final Consumer<String> log;
    private final Long2DoubleOpenHashMap costs = new Long2DoubleOpenHashMap();
    private final Long2LongOpenHashMap parents = new Long2LongOpenHashMap();
    private final Long2ByteOpenHashMap kinds = new Long2ByteOpenHashMap();
    private final LongOpenHashSet settled = new LongOpenHashSet();
    private final HunterCostHeap open = new HunterCostHeap();
    private String heldReason;
    private int heldIndex = -1;
    private HunterGrid grid;
    private HunterDimension dimension;
    private long start;
    private long startedTick;
    private long budgetTick = Long.MIN_VALUE;
    private int spent;
    private Travel travel;
    private HunterPathQuery budgetRetry;

    public HunterKnownPaths(HunterNavigation navigation, DoubleSupplier highwayTolerance, IntSupplier radius,
                     IntSupplier fieldAge, LongSupplier clockTick, Consumer<String> log) {
        this.navigation = navigation;
        this.highwayTolerance = highwayTolerance;
        this.radius = radius;
        this.fieldAge = fieldAge;
        this.clockTick = clockTick;
        this.log = log;
        costs.defaultReturnValue(Double.POSITIVE_INFINITY);
    }

    public boolean straight(HunterGrid grid, HunterDimension dimension, double x, double z, long target) {
        return navigation.knownLine(grid, dimension, x, z, target);
    }

    boolean straight(HunterGrid grid, HunterDimension dimension, double x, double z, long target, Long2ByteMap cells) {
        return navigation.knownLine(grid, dimension, x, z, target, cells);
    }

    double fieldLength(HunterGrid grid, HunterDimension dimension, double x, double z, long target) {
        if (grid == null) return Double.POSITIVE_INFINITY;
        reach(grid, dimension, x, z, target);
        if (settled.contains(target)) return costs.get(target);
        return !finished() && spent >= TICK_CELLS ? Double.NaN : Double.POSITIVE_INFINITY;
    }

    public HunterPathResult<Travel> travel(HunterPathQuery query) {
        HunterGrid grid = query.grid();
        HunterDimension dimension = query.dimension();
        double x = query.origin().x();
        double z = query.origin().z();
        long target = query.target();
        if (travel != null && travel.target() == target && travel.dimension() == dimension && travel.grid() == grid) return new HunterPathResult.Ready<>(travel);
        travel = null;
        if (straight(grid, dimension, x, z, target)) {
            travel = new Travel(target, dimension, line(x, z, target), Math.hypot(HunterCell.x(target) + .5 - x, HunterCell.z(target) + .5 - z), true, 1, 0, grid, x, z);
            return new HunterPathResult.Ready<>(travel);
        }
        HunterPathResult<Double> result = flightLength(query);
        if (!(result instanceof HunterPathResult.Ready<Double> ready)) return result.map(length -> travel);
        double length = ready.value();
        List<Long> cells = chainTo(target);
        int index = closestIndex(cells, x, z);
        travel = new Travel(target, dimension, List.copyOf(cells), length, false,
            segments(grid, dimension, x, z, cells.subList(index, cells.size())), index, grid, x, z);
        return new HunterPathResult.Ready<>(travel);
    }

    HunterPathResult<List<Long>> cellsAhead(HunterPathQuery query) {
        double x = query.origin().x();
        double z = query.origin().z();
        if (straight(query.grid(), query.dimension(), x, z, query.target())) return new HunterPathResult.Ready<>(line(x, z, query.target()));
        return flightLength(query).map(length -> {
            List<Long> cells = chainTo(query.target());
            return List.copyOf(cells.subList(closestIndex(cells, x, z), cells.size()));
        });
    }

    private HunterPathResult<Double> flightLength(HunterPathQuery query) {
        double length = fieldLength(query.grid(), query.dimension(), query.origin().x(), query.origin().z(), query.target());
        if (Double.isFinite(length)) return new HunterPathResult.Ready<>(length);
        if (Double.isNaN(length)) return new HunterPathResult.Pending<>();
        if (settled.size() < FIELD_CELLS) return new HunterPathResult.None<>(HunterPathReason.UNREACHABLE);
        if (budgetRetry != null && budgetRetry.grid() == query.grid() && budgetRetry.dimension() == query.dimension()
            && budgetRetry.target() == query.target()) return new HunterPathResult.None<>(HunterPathReason.BUDGET);
        budgetRetry = query;
        restart(query.grid(), query.dimension(), HunterCell.key((int) Math.floor(query.origin().x()), (int) Math.floor(query.origin().z())), clockTick.getAsLong());
        return new HunterPathResult.Pending<>();
    }

    private List<Long> chainTo(long target) {
        List<Long> cells = new ArrayList<>();
        for (long cell = target;; cell = parents.get(cell)) {
            cells.add(cell);
            if (cell == start) break;
        }
        Collections.reverse(cells);
        return cells;
    }

    private static int closestIndex(List<Long> cells, double x, double z) {
        int index = 0;
        double closest = Double.POSITIVE_INFINITY;
        for (int i = 0; i < cells.size(); i++) {
            double distance = Math.hypot(HunterCell.x(cells.get(i)) + .5 - x, HunterCell.z(cells.get(i)) + .5 - z);
            if (distance < closest) { closest = distance; index = i; }
        }
        return index;
    }

    private static List<Long> line(double fromX, double fromZ, long to) {
        double dx = HunterCell.x(to) + .5 - fromX;
        double dz = HunterCell.z(to) + .5 - fromZ;
        int samples = Math.max(1, (int) Math.ceil(Math.hypot(dx, dz) * 2));
        List<Long> cells = new ArrayList<>();
        cells.add(HunterCell.key((int) Math.floor(fromX), (int) Math.floor(fromZ)));
        for (int i = 1; i <= samples; i++) {
            long cell = HunterCell.key((int) Math.floor(fromX + dx * i / samples), (int) Math.floor(fromZ + dz * i / samples));
            if (cell != cells.get(cells.size() - 1)) cells.add(cell);
        }
        return List.copyOf(cells);
    }

    public int radius() { return radius.getAsInt(); }

    public Travel current() { return travel; }

    public double onwardHeading(long point, HunterGroundPoint from) {
        if (travel != null) {
            int index = travel.cells().indexOf(point);
            if (index > 0) {
                long previous = travel.cells().get(index - 1);
                return Math.atan2(HunterCell.z(point) - HunterCell.z(previous), HunterCell.x(point) - HunterCell.x(previous));
            }
        }
        return Math.atan2(HunterCell.z(point) + .5 - from.z(), HunterCell.x(point) + .5 - from.x());
    }

    public void forget() { travel = null; budgetRetry = null; }

    public void invalidate() {
        travel = null;
        budgetRetry = null;
        costs.clear();
    }

    String blocked() { return settled.size() >= FIELD_CELLS ? "budget" : "unknown"; }


    public long waypoint(HunterGrid grid, double x, double z, BlockPos feet, HunterTuning tuning) {
        Travel current = travel;
        boolean clear = applies(grid, current, x, z) && clear(grid, current, x, z);
        Long2ByteOpenHashMap cells = new Long2ByteOpenHashMap();
        while (current.index() + 1 < current.cells().size()) {
            long next = current.cells().get(current.index() + 1);
            boolean known = clear || navigation.knownLine(grid, current.dimension(), x, z, next, cells);
            boolean publicLeg = known && navigation.publicLeg(current.dimension(), feet, navigation.point(next, feet.getY()), tuning);
            if (!known || publicLeg) {
                noteHeld(known ? "public-leg" : "line-not-known", current.index());
                return current.cells().get(current.index());
            }
            current.advanceWaypoint();
        }
        heldReason = null;
        return current.cells().get(current.index());
    }

    private void noteHeld(String reason, int index) {
        if (reason.equals(heldReason) && index == heldIndex) return;
        heldReason = reason;
        heldIndex = index;
        log.accept("WAYPOINT_HELD reason=" + reason + " index=" + index);
    }

    private static boolean applies(HunterGrid grid, Travel current, double x, double z) {
        return current.straight() && x == current.originX() && z == current.originZ() && grid == current.grid();
    }

    private boolean clear(HunterGrid grid, Travel current, double x, double z) {
        double toX = HunterCell.x(current.target()) + .5;
        double toZ = HunterCell.z(current.target()) + .5;
        double dx = toX - x;
        double dz = toZ - z;
        int originCellX = (int) Math.floor(x);
        int originCellZ = (int) Math.floor(z);
        double reach = REACH + 1e-6;
        int from = (int) Math.floor(Math.min(x, toX) - reach);
        int to = (int) Math.floor(Math.max(x, toX) + reach);
        for (int cx = from; cx <= to; cx++) {
            double low = 0;
            double high = 1;
            if (dx == 0) {
                if (x < cx - reach || x > cx + 1 + reach) continue;
            } else {
                double a = (cx - reach - x) / dx;
                double b = (cx + 1 + reach - x) / dx;
                low = Math.max(0, Math.min(a, b));
                high = Math.min(1, Math.max(a, b));
                if (low > high) continue;
            }
            double zLow = z + dz * low;
            double zHigh = z + dz * high;
            int first = (int) Math.ceil(Math.min(zLow, zHigh) - reach) - 1;
            int last = (int) Math.floor(Math.max(zLow, zHigh) + reach);
            for (int cz = first; cz <= last; cz++) {
                if (cx == originCellX && cz == originCellZ) continue;
                if (navigation.blocked(grid, current.dimension(), cx, cz)) return false;
            }
        }
        return true;
    }

    public double highwayClearance(Travel current) {
        return current.cells().stream().mapToDouble(cell -> highways.distance(current.dimension(), cell)).min().orElse(Double.POSITIVE_INFINITY);
    }

    private int segments(HunterGrid grid, HunterDimension dimension, double x, double z, List<Long> cells) {
        Long2ByteOpenHashMap known = new Long2ByteOpenHashMap();
        int count = 0;
        int index = -1;
        double fromX = x;
        double fromZ = z;
        while (index + 1 < cells.size()) {
            int next = index + 1;
            while (next + 1 < cells.size() && navigation.knownLine(grid, dimension, fromX, fromZ, cells.get(next + 1), known)) next++;
            count++;
            index = next;
            fromX = HunterCell.x(cells.get(index)) + .5;
            fromZ = HunterCell.z(cells.get(index)) + .5;
        }
        return count;
    }

    private boolean finished() { return open.isEmpty() || settled.size() >= FIELD_CELLS; }

    private void reach(HunterGrid grid, HunterDimension dimension, double x, double z, long target) {
        long tick = clockTick.getAsLong();
        if (budgetTick != tick) { budgetTick = tick; spent = 0; }
        long began = System.nanoTime();
        if (this.grid != grid || this.dimension != dimension || costs.isEmpty()
            || Math.hypot(HunterCell.x(start) + .5 - x, HunterCell.z(start) + .5 - z) > radius.getAsInt()
            || finished() && tick - startedTick > Math.max(fieldAge.getAsInt(), FIELD_CELLS / TICK_CELLS + 1)) {
            restart(grid, dimension, HunterCell.key((int) Math.floor(x), (int) Math.floor(z)), tick);
        }
        if (settled.contains(target) || finished() || spent >= TICK_CELLS) return;
        while (!settled.contains(target) && !finished() && spent < TICK_CELLS) {
            open.poll();
            if (settled.contains(open.polledCell())) continue;
            spent++;
            expand(open.polledCell(), open.polledCost());
        }
        log.accept("KNOWN_FIELD cells=" + settled.size() + " settled=" + settled.contains(target)
            + " ms=" + Math.round((System.nanoTime() - began) / 100_000.0) / 10.0 + " ticks=" + (tick - startedTick + 1) + " tickCells=" + spent);
        if (!settled.contains(target) && finished() && tick - startedTick > Math.max(fieldAge.getAsInt(), FIELD_CELLS / TICK_CELLS + 1)) {
            restart(grid, dimension, HunterCell.key((int) Math.floor(x), (int) Math.floor(z)), tick);
            reach(grid, dimension, x, z, target);
        }
    }

    private void restart(HunterGrid grid, HunterDimension dimension, long from, long tick) {
        this.grid = grid;
        this.dimension = dimension;
        start = from;
        startedTick = tick;
        costs.clear();
        parents.clear();
        kinds.clear();
        settled.clear();
        open.clear();
        costs.put(from, 0.0);
        open.add(from, 0);
    }

    private void expand(long cell, double reached) {
        if (!settled.add(cell)) return;
        int x = HunterCell.x(cell);
        int z = HunterCell.z(cell);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (dx == 0 && dz == 0) continue;
            long next = HunterCell.key(x + dx, z + dz);
            if (settled.contains(next)) continue;
            byte kind = kind(next);
            if (kind == UNSEEN) continue;
            double cost = reached + (dx != 0 && dz != 0 ? DIAGONAL : 1) * (kind == NEAR_HIGHWAY ? HIGHWAY_COST : 1);
            if (cost >= costs.get(next)) continue;
            costs.put(next, cost);
            parents.put(next, cell);
            open.add(next, cost);
        }
    }

    private byte kind(long cell) {
        byte known = kinds.get(cell);
        if (known != 0) return known;
        byte kind = navigation.blocked(grid, dimension, HunterCell.x(cell), HunterCell.z(cell)) ? UNSEEN
            : highways.near(dimension, cell, highwayTolerance.getAsDouble()) ? NEAR_HIGHWAY : OPEN;
        kinds.put(cell, kind);
        return kind;
    }

    public static final class Travel {
        private final long target;
        private final HunterDimension dimension;
        private final List<Long> cells;
        private final double length;
        private final boolean straight;
        private final int segments;
        private final double[] remaining;
        private final HunterGrid grid;
        private final double originX;
        private final double originZ;
        private int index;

        private Travel(long target, HunterDimension dimension, List<Long> cells, double length, boolean straight, int segments, int index,
                       HunterGrid grid, double originX, double originZ) {
            this.grid = grid;
            this.originX = originX;
            this.originZ = originZ;
            this.target = target;
            this.dimension = dimension;
            this.cells = cells;
            this.length = length;
            this.straight = straight;
            this.segments = segments;
            this.index = index;
            remaining = new double[cells.size()];
            for (int i = cells.size() - 2; i >= 0; i--) remaining[i] = remaining[i + 1]
                + Math.hypot(HunterCell.x(cells.get(i + 1)) - HunterCell.x(cells.get(i)), HunterCell.z(cells.get(i + 1)) - HunterCell.z(cells.get(i)));
        }

        public double remaining(double x, double z) {
            return Math.hypot(HunterCell.x(cells.get(index)) + .5 - x, HunterCell.z(cells.get(index)) + .5 - z) + remaining[index];
        }

    List<Long> cells() { return Collections.unmodifiableList(cells); }
    public HunterDimension dimension() { return dimension; }
    HunterGrid grid() { return grid; }
    int index() { return index; }
    public double length() { return length; }
    double originX() { return originX; }
    double originZ() { return originZ; }
    public int segments() { return segments; }
    public boolean straight() { return straight; }
    public long target() { return target; }

        void advanceWaypoint() { index++; }

        public List<Long> beyondWaypoint(long waypoint) {
            return cells.get(index) == waypoint && index + 1 < cells.size() ? List.copyOf(cells.subList(index + 1, cells.size())) : List.of();
        }
}
}
