package com.hunterbuddy.behavior.hunter.trail.following;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterSpatialIndex;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongConsumer;
import java.util.function.LongPredicate;

public final class HunterRouteTrace {
    private static final int BATCH_CELLS = 32;
    private static final String LIVE_PIECE = "live";
    private final LongPredicate resident;
    private final LongConsumer changed;
    private final HunterSpatialIndex<Piece> index = new HunterSpatialIndex<>();
    private final Map<Long, List<Piece>> owned = new HashMap<>();
    private static final int HEADING_CELLS = 8;
    private final List<Long> recent = new ArrayList<>();
    private final ArrayDeque<Long> history = new ArrayDeque<>();
    private Long previous;

    public record Piece(String id, List<Long> line) {
        public Piece { line = List.copyOf(line); }
        long owner() { long cell = line.get(line.size() / 2); return HunterRegion.key(HunterCell.x(cell), HunterCell.z(cell)); }
    }

    public HunterRouteTrace(LongPredicate resident, LongConsumer changed) {
        this.resident = resident;
        this.changed = changed;
    }

    public void add(long cell) {
        if (!recent.isEmpty() && recent.getLast() == cell) return;
        previous = recent.isEmpty() ? null : recent.getLast();
        recent.add(cell);
        history.addLast(cell);
        if (history.size() > HEADING_CELLS) history.removeFirst();
        if (recent.size() >= BATCH_CELLS) commit();
    }

    public void end() {
        commit();
        recent.clear();
        history.clear();
        previous = null;
    }

    public double settledHeading() { return history.size() == HEADING_CELLS && !history.getFirst().equals(history.getLast()) ? heading() : Double.NaN; }

    public double heading() {
        if (history.size() < 3) return Double.NaN;
        HunterGroundPoint from = HunterPolyline.point(history.getFirst()), to = HunterPolyline.point(history.getLast());
        return Math.atan2(to.z() - from.z(), to.x() - from.x());
    }

    List<Piece> around(int x, int z, int radius) {
        List<Piece> found = new ArrayList<>(index.query(x - radius, z - radius, x + radius, z + radius));
        List<Long> live = HunterPolyline.simplify(recent);
        if (live.size() >= 2) found.add(new Piece(LIVE_PIECE, live));
        return found;
    }

    public boolean followed(long cell, double halfWidth) {
        HunterGroundPoint point = HunterPolyline.point(cell);
        boolean ahead = aheadOfHead(point);
        if (recent.size() == 1 && !ahead && point.distanceTo(HunterPolyline.point(recent.getFirst())) <= halfWidth) return true;
        for (Piece piece : around(HunterCell.x(cell), HunterCell.z(cell), (int) Math.ceil(halfWidth))) {
            HunterPolyline.Projection projection = HunterPolyline.project(piece.line(), point);
            if (projection.distance() > halfWidth || ahead && endsAtHead(piece, projection)) continue;
            return true;
        }
        return false;
    }

    private boolean aheadOfHead(HunterGroundPoint point) {
        if (recent.isEmpty() || previous == null) return false;
        HunterGroundPoint head = HunterPolyline.point(recent.getLast()), back = HunterPolyline.point(previous);
        return (point.x() - head.x()) * (head.x() - back.x()) + (point.z() - head.z()) * (head.z() - back.z()) > 0;
    }

    private boolean endsAtHead(Piece piece, HunterPolyline.Projection projection) {
        long head = recent.getLast();
        return piece.line().getLast() == head && projection.cursor() >= piece.line().size() - 1;
    }

    public List<Piece> snapshot(long region) { return List.copyOf(owned.getOrDefault(region, List.of())); }

    public void install(List<Piece> saved, long region) {
        if (saved == null) return;
        for (Piece piece : saved) if (piece.owner() == region) put(piece);
    }

    public void evict(long region) {
        for (Piece piece : owned.getOrDefault(region, List.of())) index.remove(piece.id());
        owned.remove(region);
    }

    private void commit() {
        if (recent.isEmpty()) return;
        List<Long> line = HunterPolyline.simplify(recent);
        long last = recent.getLast();
        recent.clear();
        recent.add(last);
        if (line.size() < 2) return;
        Piece piece = new Piece(UUID.randomUUID().toString(), line);
        if (!resident.test(piece.owner())) return;
        put(piece);
        changed.accept(piece.owner());
    }

    private void put(Piece piece) {
        int minX = piece.line().stream().mapToInt(HunterCell::x).min().orElseThrow();
        int minZ = piece.line().stream().mapToInt(HunterCell::z).min().orElseThrow();
        int maxX = piece.line().stream().mapToInt(HunterCell::x).max().orElseThrow();
        int maxZ = piece.line().stream().mapToInt(HunterCell::z).max().orElseThrow();
        index.put(piece.id(), minX, minZ, maxX, maxZ, piece);
        owned.computeIfAbsent(piece.owner(), key -> new ArrayList<>()).add(piece);
    }
}
