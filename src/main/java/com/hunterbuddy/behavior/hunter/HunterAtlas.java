package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

final class HunterAtlas {
    private static final int ROUTE_BATCH_CHUNKS = 64;
    private static final int TELEPORT_CHUNKS = 8;
    private static final int SAVE_TICKS = 100;
    private static final int BLOCKS_PER_CHUNK = 16;
    private final HunterAtlasFile file;
    private final Map<Long, HunterAtlasData.Tile> tiles = new HashMap<>();
    private final Map<Long, CompletableFuture<HunterAtlasData.Tile>> loading = new HashMap<>();
    private final Map<Long, HunterAtlasData.Tile> dirty = new HashMap<>();
    private final Map<Long, Map<String, HunterAtlasData.Line>> queuedLines = new HashMap<>();
    private final Map<Long, Map<String, HunterAtlasData.Mark>> queuedMarks = new HashMap<>();
    private final Map<String, Signature> recorded = new HashMap<>();
    private final List<Save> saving = new ArrayList<>();
    private final List<Long> recent = new ArrayList<>();
    private String routeId = UUID.randomUUID().toString();
    private long savedAt;
    private Throwable failure;
    private String followed;

    private record Signature(List<Long> line, HunterAtlasData.Kind kind, HunterAtlasData.Summary summary) {}
    private record Save(CompletableFuture<Void> future, Map<Long, HunterAtlasData.Tile> batch) {}

    HunterAtlas(HunterAtlasFile file) { this.file = file; }
    String followed() { return followed; }
    void releaseFollow() { followed = null; }
    boolean unavailable() { poll(); return failure != null || file.failed(); }

    void observe(HunterGrid grid) {
        followed = grid.trailMap.engaged();
        Set<String> frontiers = new HashSet<>();
        for (HunterFrontier frontier : grid.frontier.values()) {
            frontiers.add(frontier.segment());
            mark(new HunterAtlasData.Mark(frontier.id(), HunterAtlasData.Marker.FRONTIER, frontier.target()));
        }
        for (HunterTrailMap.Branch branch : grid.trailMap.branches()) {
            HunterTrailMap.Tip tip = grid.trailMap.tip(branch.id());
            HunterAtlasData.State state = grid.traversed.contains(branch.id()) || tip != null && tip.closed() ? HunterAtlasData.State.CLOSED
                : frontiers.contains(branch.id()) ? HunterAtlasData.State.FRONTIER : HunterAtlasData.State.KNOWN;
            line(branch.id(), HunterAtlasData.Kind.BRANCH, branch.line(), state);
            if (tip != null && tip.closed()) mark(new HunterAtlasData.Mark(branch.id(), HunterAtlasData.Marker.CLOSED, tip.cell()));
        }
        for (HunterTrailMap.Junction junction : grid.trailMap.junctions()) mark(new HunterAtlasData.Mark(junction.id(), HunterAtlasData.Marker.JUNCTION, junction.cell()));
        for (HunterNode node : grid.nodes.values()) {
            if (node.score > 0) mark(new HunterAtlasData.Mark(node.id, HunterAtlasData.Marker.CANDIDATE, HunterCell.key(node.chunkX, node.chunkZ)));
        }
        poll();
    }

    void trace(long cell) {
        if (!recent.isEmpty() && recent.getLast() == cell) return;
        if (!recent.isEmpty() && HunterPolyline.distance(recent.getLast(), cell) > TELEPORT_CHUNKS) end();
        recent.add(cell);
        if (recent.size() > 1) line(routeId, HunterAtlasData.Kind.ROUTE, recent, HunterAtlasData.State.KNOWN);
        if (recent.size() >= ROUTE_BATCH_CHUNKS) {
            recorded.remove(routeId);
            recent.clear();
            recent.add(cell);
            routeId = UUID.randomUUID().toString();
        }
    }

    void end() { recorded.remove(routeId); recent.clear(); routeId = UUID.randomUUID().toString(); followed = null; flush(); }

    void line(String id, HunterAtlasData.Kind kind, List<Long> points, HunterAtlasData.State state) {
        if (points.size() < 2) return;
        HunterAtlasData.Summary summary = new HunterAtlasData.Summary(HunterPolyline.length(points) * BLOCKS_PER_CHUNK, state);
        List<Long> compact = HunterPolyline.simplify(points);
        Signature signature = new Signature(compact, kind, summary);
        if (signature.equals(recorded.get(id))) return;
        recorded.put(id, signature);
        Map<Long, List<List<Long>>> pieces = split(compact);
        for (var piece : pieces.entrySet()) {
            List<List<List<Long>>> levels = new ArrayList<>();
            for (double tolerance : HunterAtlasData.DETAIL_CHUNKS) levels.add(piece.getValue().stream().map(line -> HunterPolyline.simplify(line, tolerance)).toList());
            queuedLines.computeIfAbsent(piece.getKey(), key -> new HashMap<>()).put(id, new HunterAtlasData.Line(id, kind, List.copyOf(levels), summary));
            request(piece.getKey());
        }
    }

    void mark(HunterAtlasData.Mark mark) {
        long key = HunterAtlasData.tile(mark.cell());
        queuedMarks.computeIfAbsent(key, ignored -> new HashMap<>()).put(switch (mark.marker()) {
            case BOT_PORTAL, USER_PORTAL, PORTAL -> "portal:" + mark.id();
            default -> mark.marker() + ":" + mark.id();
        }, mark);
        request(key);
    }

    List<HunterAtlasData.Tile> view(HunterAtlasData.Bounds bounds) {
        poll();
        List<HunterAtlasData.Tile> visible = new ArrayList<>();
        for (long key : keys()) if (bounds.contains(key)) {
            request(key);
            HunterAtlasData.Tile tile = tiles.get(key);
            if (tile != null) visible.add(tile);
        }
        return visible;
    }

    HunterAtlasData.Bounds bounds() {
        Set<Long> keys = keys();
        if (keys.isEmpty()) return null;
        double minX = keys.stream().mapToInt(HunterCell::x).min().orElseThrow() * (double) HunterAtlasData.REGION_CHUNKS;
        double minZ = keys.stream().mapToInt(HunterCell::z).min().orElseThrow() * (double) HunterAtlasData.REGION_CHUNKS;
        double maxX = (keys.stream().mapToInt(HunterCell::x).max().orElseThrow() + 1.0) * HunterAtlasData.REGION_CHUNKS;
        double maxZ = (keys.stream().mapToInt(HunterCell::z).max().orElseThrow() + 1.0) * HunterAtlasData.REGION_CHUNKS;
        return new HunterAtlasData.Bounds(minX, minZ, maxX, maxZ);
    }

    void saveIfDue(long tick) { if (tick - savedAt >= SAVE_TICKS) { savedAt = tick; flush(); } }

    void flush() {
        poll();
        Map<Long, HunterAtlasData.Tile> batch = new HashMap<>(dirty);
        Set<Long> queued = new HashSet<>(queuedLines.keySet());
        queued.addAll(queuedMarks.keySet());
        for (long key : queued) {
            HunterAtlasData.Tile existing = batch.getOrDefault(key, HunterAtlasData.Tile.empty());
            Map<String, HunterAtlasData.Line> lines = new HashMap<>(existing.lines());
            Map<String, HunterAtlasData.Mark> marks = new HashMap<>(existing.marks());
            lines.putAll(queuedLines.getOrDefault(key, Map.of()));
            marks.putAll(queuedMarks.getOrDefault(key, Map.of()));
            batch.put(key, new HunterAtlasData.Tile(lines, marks));
        }
        if (batch.isEmpty()) return;
        dirty.clear();
        batch = Map.copyOf(batch);
        saving.add(new Save(file.save(batch), batch));
    }

    void reset() {
        tiles.clear(); loading.clear(); dirty.clear(); queuedLines.clear(); queuedMarks.clear(); recorded.clear(); recent.clear(); saving.clear();
        failure = null;
        followed = null;
        saving.add(new Save(file.clear(), Map.of()));
    }

    private Set<Long> keys() {
        Set<Long> keys = new HashSet<>(file.keys());
        keys.addAll(tiles.keySet()); keys.addAll(queuedLines.keySet()); keys.addAll(queuedMarks.keySet());
        return keys;
    }

    private void request(long key) {
        if (!tiles.containsKey(key)) loading.computeIfAbsent(key, file::load);
    }

    private void poll() {
        for (var item : List.copyOf(loading.entrySet())) if (item.getValue().isDone()) {
            try { tiles.put(item.getKey(), item.getValue().join()); }
            catch (RuntimeException ex) { failure = ex; }
            loading.remove(item.getKey());
        }
        Set<Long> changed = new HashSet<>(queuedLines.keySet());
        changed.addAll(queuedMarks.keySet());
        for (long key : changed) {
            HunterAtlasData.Tile tile = tiles.get(key);
            if (tile == null) continue;
            Map<String, HunterAtlasData.Line> lines = new HashMap<>(tile.lines());
            Map<String, HunterAtlasData.Mark> marks = new HashMap<>(tile.marks());
            lines.putAll(queuedLines.getOrDefault(key, Map.of()));
            marks.putAll(queuedMarks.getOrDefault(key, Map.of()));
            HunterAtlasData.Tile next = new HunterAtlasData.Tile(lines, marks);
            if (!next.equals(tile)) { tiles.put(key, next); dirty.put(key, next); }
            queuedLines.remove(key); queuedMarks.remove(key);
        }
        for (Save save : List.copyOf(saving)) if (save.future().isDone()) {
            try { save.future().join(); }
            catch (RuntimeException ex) { failure = ex; save.batch().forEach(dirty::putIfAbsent); }
            saving.remove(save);
        }
    }

    private static Map<Long, List<List<Long>>> split(List<Long> points) {
        Map<Long, List<List<Long>>> tiles = new LinkedHashMap<>();
        List<Long> run = new ArrayList<>();
        long owner = HunterAtlasData.tile(points.getFirst());
        run.add(points.getFirst());
        for (int i = 1; i < points.size(); i++) {
            long from = points.get(i - 1);
            long to = points.get(i);
            int dx = HunterCell.x(to) - HunterCell.x(from);
            int dz = HunterCell.z(to) - HunterCell.z(from);
            int samples = Math.max(1, Math.max(Math.abs(dx), Math.abs(dz)));
            for (int sample = 1; sample <= samples; sample++) {
                double fraction = (double) sample / samples;
                long cell = HunterCell.key(HunterCell.x(from) + (int) Math.round(dx * fraction), HunterCell.z(from) + (int) Math.round(dz * fraction));
                long next = HunterAtlasData.tile(cell);
                if (next != owner) {
                    long previous = run.getLast();
                    run.add(cell);
                    tiles.computeIfAbsent(owner, key -> new ArrayList<>()).add(List.copyOf(run));
                    run = new ArrayList<>(); run.add(previous);
                    owner = next;
                }
                if (run.getLast() != cell) run.add(cell);
            }
        }
        if (run.size() > 1) tiles.computeIfAbsent(owner, key -> new ArrayList<>()).add(List.copyOf(run));
        return tiles;
    }
}
