package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public final class HunterAtlasScene {
    private static final int RETURN_MARKER_RADIUS = 1;
    private static final int WINDOW_CACHE = 8;
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "hunter-atlas-scene");
        thread.setDaemon(true);
        return thread;
    });
    private final Map<Key, Frame> frames = new ConcurrentHashMap<>();
    private final Set<Key> requested = ConcurrentHashMap.newKeySet();
    private final Queue<Key> pending = new ConcurrentLinkedQueue<>();
    private final Queue<HunterAtlasData.Bounds> interests = new ConcurrentLinkedQueue<>();
    private final LinkedHashMap<Key, Boolean> windows = new LinkedHashMap<>(16, .75f, true);
    private final AtomicBoolean busy = new AtomicBoolean();
    private volatile Source source;
    private volatile Frame recent = Frame.EMPTY;
    private volatile Frame recentOverlay = Frame.EMPTY;

    record Source(long revision, Map<Long, HunterAtlasTerrainTile> terrain, List<HunterAtlasData.Tile> tiles,
                  String followed, HunterAtlasData.Fates fates, List<Long> returnPath, Set<Long> veil, HunterAtlasPlan plan, Map<String, Double> widths) {}
    record Hit(HunterAtlasData.Line line, HunterAtlasData.Role role, double x1, double z1, double x2, double z2, double halfWidth) {}
    record Path(Hit hit, HunterAtlasData.Role role) {}
    public record Group(double x, double z, List<HunterAtlasData.Mark> marks, int color) {}
    record Frame(long revision, List<HunterAtlasTerrainTile.Rect> terrain, List<Path> paths, List<Group> groups,
                 Map<Long, List<Hit>> hits, double hitStep, Map<Long, HunterAtlasTerrainTile> tiles, List<HunterAtlasTerrainTile.Rect> trails,
                 List<HunterAtlasTerrainTile.Rect> veil, List<HunterAtlasTerrainTile.Rect> planReached, List<HunterAtlasTerrainTile.Rect> planUnreached, List<HunterAtlasTerrainTile.Rect> planReturn,
                 Map<String, List<Hit>> branches) {
        static final Frame EMPTY = new Frame(-1, List.of(), List.of(), List.of(), Map.of(), 1, Map.of(), List.of(), List.of(), List.of(), List.of(), List.of(), Map.of());
        boolean trailAt(double x, double z) {
            int cx = (int) Math.floor(x), cz = (int) Math.floor(z);
            HunterAtlasTerrainTile tile = tiles.get(HunterRegion.key(cx, cz));
            return tile != null && tile.cell(Math.floorMod(cz, 32) * 32 + Math.floorMod(cx, 32)) >= HunterAtlasTerrainTile.TRAIL;
        }
        String terrainAt(double x, double z) {
            int cx = (int) Math.floor(x), cz = (int) Math.floor(z);
            HunterAtlasTerrainTile tile = tiles.get(HunterRegion.key(cx, cz));
            return tile == null ? HunterAtlasTerrainTile.label(HunterAtlasTerrainTile.UNKNOWN) : tile.describe(Math.floorMod(cz, 32) * 32 + Math.floorMod(cx, 32));
        }
        List<Hit> at(double x, double z) { return hits.getOrDefault(bucket(x, z, hitStep), List.of()); }
        List<Hit> segmentsOf(String lineId) { return branches.getOrDefault(lineId, List.of()); }
    }
    private record Key(int minX, int minZ, int maxX, int maxZ, int level, int markers, boolean history, boolean overlay, int hidden) {
        HunterAtlasData.Bounds bounds() { return new HunterAtlasData.Bounds(minX * 32.0, minZ * 32.0, (maxX + 1.0) * 32, (maxZ + 1.0) * 32); }
    }

    Frame request(HunterAtlasData.Bounds bounds, double scale, boolean history, boolean overlay, int hidden) {
        int level = Math.clamp((int) Math.ceil(Math.log(1 / scale) / Math.log(2)), 0, 24);
        int markers = Math.clamp((int) Math.ceil(Math.log(12 / scale) / Math.log(2)), -4, 28);
        Key key = new Key((int) Math.floor(bounds.minX() / 32), (int) Math.floor(bounds.minZ() / 32),
            (int) Math.floor(bounds.maxX() / 32), (int) Math.floor(bounds.maxZ() / 32), level, markers, history, overlay, hidden);
        if (requested.add(key)) {
            pending.add(key);
            interests.add(key.bounds());
        }
        return frames.getOrDefault(key, overlay ? recentOverlay : recent);
    }

    List<HunterAtlasData.Bounds> interests() {
        List<HunterAtlasData.Bounds> found = new ArrayList<>();
        HunterAtlasData.Bounds bounds;
        while ((bounds = interests.poll()) != null) found.add(bounds);
        return found;
    }

    void update(Source next) {
        source = next;
        if (!busy.compareAndSet(false, true)) return;
        WORKER.execute(() -> {
            try {
                Key key;
                List<Key> fresh = new ArrayList<>();
                while ((key = pending.poll()) != null) { windows.put(key, true); fresh.add(key); }
                while (windows.size() > WINDOW_CACHE) {
                    Key oldest = windows.keySet().iterator().next();
                    windows.remove(oldest);
                    frames.remove(oldest);
                    requested.remove(oldest);
                }
                Source snapshot = source;
                List<Key> order = new ArrayList<>(fresh);
                windows.keySet().stream().filter(window -> !fresh.contains(window)).forEach(order::add);
                for (Key window : order) {
                    if (!windows.containsKey(window)) continue;
                    Frame previous = frames.get(window);
                    if (previous == null || previous.revision() != snapshot.revision()) {
                        try {
                            Frame built = build(snapshot, window);
                            frames.put(window, built);
                            if (window.overlay()) recentOverlay = built; else recent = built;
                        }
                        catch (RuntimeException ex) { frames.put(window, new Frame(snapshot.revision(), List.of(), List.of(), List.of(), Map.of(), 1, Map.of(), List.of(), List.of(), List.of(), List.of(), List.of(), Map.of())); }
                    }
                }
            } finally { busy.set(false); }
        });
    }

    private static Frame build(Source source, Key key) {
        HunterAtlasData.Bounds bounds = key.bounds();
        List<HunterAtlasTerrainTile.Rect> terrain = key.overlay() ? List.of() : terrain(source.terrain(), key);
        Map<Long, List<Hit>> hits = new HashMap<>();
        Map<String, List<Hit>> branches = new HashMap<>();
        List<Path> paths = new ArrayList<>();
        Map<String, HunterAtlasData.Mark> marks = new HashMap<>();
        double hitStep = Math.scalb(8.0, key.level());
        for (HunterAtlasData.Tile tile : source.tiles()) {
            for (HunterAtlasData.Mark mark : key.overlay() ? List.<HunterAtlasData.Mark>of() : tile.marks().values()) {
                double x = HunterCell.x(mark.cell()) + .5, z = HunterCell.z(mark.cell()) + .5;
                if ((key.hidden() >> mark.marker().ordinal() & 1) == 0 && inside(bounds, x, z)) marks.put(mark.marker() + ":" + mark.id() + ":" + mark.cell(), mark);
            }
            for (HunterAtlasData.Line line : tile.lines().values()) {
                HunterAtlasData.Role role = role(source, line);
                if (line.kind() != HunterAtlasData.Kind.BRANCH && (key.overlay() || !key.history())) continue;
                for (List<Long> piece : line.levels().get(Math.min(key.level() / 2, line.levels().size() - 1))) for (int at = 1; at < piece.size(); at++) {
                    long from = piece.get(at - 1), to = piece.get(at);
                    Hit hit = new Hit(line, role, HunterCell.x(from) + .5, HunterCell.z(from) + .5, HunterCell.x(to) + .5, HunterCell.z(to) + .5,
                        source.widths().getOrDefault(line.id(), 0.0) / 2);
                    if (line.kind() == HunterAtlasData.Kind.BRANCH && !key.overlay()) {
                        index(hits, hit, bounds, hitStep);
                        branches.computeIfAbsent(line.id(), ignored -> new ArrayList<>()).add(hit);
                    }
                    else if (intersects(bounds, hit)) paths.add(new Path(hit, role));
                }
            }
        }
        List<Long> returning = key.overlay() ? List.of() : source.returnPath();
        for (int at = 1; at < returning.size(); at++) {
            long from = returning.get(at - 1), to = returning.get(at);
            Hit hit = new Hit(null, HunterAtlasData.Role.RETURN, HunterCell.x(from) + .5, HunterCell.z(from) + .5, HunterCell.x(to) + .5, HunterCell.z(to) + .5, 0);
            if (intersects(bounds, hit)) paths.add(new Path(hit, HunterAtlasData.Role.RETURN));
        }
        if (!key.overlay()) {
            addLegs(paths, source.plan().route(), HunterAtlasData.Role.ROUTE, bounds);
            addLegs(paths, source.plan().transit(), HunterAtlasData.Role.TRANSIT, bounds);
            addLegs(paths, source.plan().retraced(), HunterAtlasData.Role.RETRACED, bounds);
        }
        Map<Long, List<Hit>> immutable = new HashMap<>();
        hits.forEach((bucket, list) -> immutable.put(bucket, List.copyOf(list)));
        return new Frame(source.revision(), List.copyOf(terrain), List.copyOf(paths), groups(marks.values(), Math.scalb(1.0, key.markers())),
            Map.copyOf(immutable), hitStep, source.terrain(), key.overlay() ? trails(source.terrain(), key) : List.of(),
            key.overlay() ? List.of() : HunterVeilRects.of(source.veil(), bounds), key.overlay() ? List.of() : planBlocks(source.plan(), true, bounds),
            key.overlay() ? List.of() : planBlocks(source.plan(), false, bounds), key.overlay() || source.plan().returnCell() == null ? List.of()
                : List.of(new HunterAtlasTerrainTile.Rect(HunterCell.x(source.plan().returnCell()) - RETURN_MARKER_RADIUS, HunterCell.z(source.plan().returnCell()) - RETURN_MARKER_RADIUS,
                    2 * RETURN_MARKER_RADIUS + 1, 2 * RETURN_MARKER_RADIUS + 1, 0)),
            copyOf(branches));
    }

    private static Map<String, List<Hit>> copyOf(Map<String, List<Hit>> branches) {
        Map<String, List<Hit>> immutable = new HashMap<>();
        branches.forEach((id, list) -> immutable.put(id, List.copyOf(list)));
        return Map.copyOf(immutable);
    }

    private static void addLegs(List<Path> paths, List<List<Long>> legs, HunterAtlasData.Role role, HunterAtlasData.Bounds bounds) {
        for (List<Long> leg : legs) for (int at = 1; at < leg.size(); at++) {
            long from = leg.get(at - 1), to = leg.get(at);
            Hit hit = new Hit(null, role, HunterCell.x(from) + .5, HunterCell.z(from) + .5, HunterCell.x(to) + .5, HunterCell.z(to) + .5, 0);
            if (intersects(bounds, hit)) paths.add(new Path(hit, role));
        }
    }

    private static List<HunterAtlasTerrainTile.Rect> planBlocks(HunterAtlasPlan plan, boolean reached, HunterAtlasData.Bounds bounds) {
        List<HunterAtlasTerrainTile.Rect> rects = new ArrayList<>();
        for (HunterAtlasPlan.Block block : plan.blocks()) {
            if (block.reached() != reached) continue;
            if (block.x() + block.size() >= bounds.minX() && block.x() <= bounds.maxX() && block.z() + block.size() >= bounds.minZ() && block.z() <= bounds.maxZ()) {
                rects.add(new HunterAtlasTerrainTile.Rect(block.x(), block.z(), block.size(), block.size(), 0));
            }
        }
        return rects;
    }

    private static List<HunterAtlasTerrainTile.Rect> terrain(Map<Long, HunterAtlasTerrainTile> tiles, Key key) {
        List<HunterAtlasTerrainTile.Rect> rectangles = new ArrayList<>();
        Map<Long, long[]> coarse = new HashMap<>();
        int step = 1 << key.level();
        for (HunterAtlasTerrainTile tile : tiles.values()) {
            int x = HunterCell.x(tile.key()), z = HunterCell.z(tile.key());
            if (x < key.minX() || x > key.maxX() || z < key.minZ() || z > key.maxZ()) continue;
            if (key.level() < 5) rectangles.addAll(tile.level(key.level()));
            else {
                long bucket = HunterCell.key(Math.floorDiv(x * 32, step), Math.floorDiv(z * 32, step));
                long[] counts = coarse.computeIfAbsent(bucket, ignored -> new long[HunterAtlasTerrainTile.PALETTE]);
                int[] add = tile.counts();
                for (int state = 0; state < counts.length; state++) counts[state] += add[state];
            }
        }
        coarse.forEach((bucket, counts) -> rectangles.add(new HunterAtlasTerrainTile.Rect(HunterCell.x(bucket) * (double) step,
            HunterCell.z(bucket) * (double) step, step, step, HunterAtlasTerrainTile.color(counts, (long) step * step))));
        return rectangles;
    }

    private static List<HunterAtlasTerrainTile.Rect> trails(Map<Long, HunterAtlasTerrainTile> tiles, Key key) {
        int step = 1 << key.level();
        Map<Long, Byte> strongest = new HashMap<>();
        for (HunterAtlasTerrainTile tile : tiles.values()) {
            int x = HunterCell.x(tile.key()), z = HunterCell.z(tile.key());
            if (x < key.minX() || x > key.maxX() || z < key.minZ() || z > key.maxZ()) continue;
            if (step >= HunterRegion.CHUNKS) strongest.merge(HunterCell.key(Math.floorDiv(x * HunterRegion.CHUNKS, step),
                Math.floorDiv(z * HunterRegion.CHUNKS, step)), tile.strongest(), (a, b) -> (byte) Math.max(a, b));
            else for (int index = 0; index < HunterRegion.CHUNKS * HunterRegion.CHUNKS; index++) {
                byte state = tile.cell(index);
                if (state < HunterAtlasTerrainTile.TRAIL) continue;
                long bucket = HunterCell.key(Math.floorDiv(x * HunterRegion.CHUNKS + index % HunterRegion.CHUNKS, step),
                    Math.floorDiv(z * HunterRegion.CHUNKS + index / HunterRegion.CHUNKS, step));
                strongest.merge(bucket, state, (a, b) -> (byte) Math.max(a, b));
            }
        }
        List<HunterAtlasTerrainTile.Rect> rectangles = new ArrayList<>();
        strongest.forEach((bucket, state) -> {
            if (state >= HunterAtlasTerrainTile.TRAIL) rectangles.add(new HunterAtlasTerrainTile.Rect(HunterCell.x(bucket) * (double) step,
                HunterCell.z(bucket) * (double) step, step, step, HunterAtlasTerrainTile.swatch(state)));
        });
        return List.copyOf(rectangles);
    }

    private static HunterAtlasData.Role role(Source source, HunterAtlasData.Line line) {
        return switch (line.kind()) {
            case ROUTE -> HunterAtlasData.Role.ROUTE;
            case CROSSING -> HunterAtlasData.Role.CROSSING;
            case BRANCH -> branchRole(source, line);
        };
    }

    private static void index(Map<Long, List<Hit>> hits, Hit hit, HunterAtlasData.Bounds bounds, double step) {
        double reach = Math.max(step, hit.halfWidth());
        int minX = (int) Math.floor(Math.max(bounds.minX(), Math.min(hit.x1(), hit.x2()) - reach) / step);
        int maxX = (int) Math.floor(Math.min(bounds.maxX(), Math.max(hit.x1(), hit.x2()) + reach) / step);
        int minZ = (int) Math.floor(Math.max(bounds.minZ(), Math.min(hit.z1(), hit.z2()) - reach) / step);
        int maxZ = (int) Math.floor(Math.min(bounds.maxZ(), Math.max(hit.z1(), hit.z2()) + reach) / step);
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) hits.computeIfAbsent(HunterCell.key(x, z), ignored -> new ArrayList<>()).add(hit);
    }

    private static final class MarkerGroup {
        private final double anchorX;
        private final double anchorZ;
        private final List<HunterAtlasData.Mark> marks = new ArrayList<>();
        private double x;
        private double z;

        private MarkerGroup(double x, double z) { anchorX = x; anchorZ = z; }
        private void add(HunterAtlasData.Mark mark, double x, double z) { marks.add(mark); this.x += x; this.z += z; }
    }

    private static List<Group> groups(java.util.Collection<HunterAtlasData.Mark> marks, double step) {
        Map<Long, List<MarkerGroup>> buckets = new HashMap<>();
        List<MarkerGroup> collected = new ArrayList<>();
        List<HunterAtlasData.Mark> ordered = marks.stream().sorted(Comparator.comparing((HunterAtlasData.Mark mark) -> mark.marker().ordinal())
            .thenComparing(HunterAtlasData.Mark::id).thenComparingLong(HunterAtlasData.Mark::cell)).toList();
        for (HunterAtlasData.Mark mark : ordered) {
            double x = HunterCell.x(mark.cell()) + .5, z = HunterCell.z(mark.cell()) + .5;
            long key = bucket(x, z, step);
            MarkerGroup nearest = null;
            double distance = step;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                long neighbor = HunterCell.key(HunterCell.x(key) + dx, HunterCell.z(key) + dz);
                for (MarkerGroup group : buckets.getOrDefault(neighbor, List.of())) {
                    double next = Math.hypot(x - group.anchorX, z - group.anchorZ);
                    if (next <= distance) { nearest = group; distance = next; }
                }
            }
            if (nearest == null) {
                nearest = new MarkerGroup(x, z);
                buckets.computeIfAbsent(key, ignored -> new ArrayList<>()).add(nearest);
                collected.add(nearest);
            }
            nearest.add(mark, x, z);
        }
        List<Group> groups = new ArrayList<>();
        for (MarkerGroup group : collected) groups.add(new Group(group.x / group.marks.size(), group.z / group.marks.size(), List.copyOf(group.marks),
            group.marks.getFirst().marker().color));
        return List.copyOf(groups);
    }

    private static long bucket(double x, double z, double step) { return HunterCell.key((int) Math.floor(x / step), (int) Math.floor(z / step)); }
    private static boolean inside(HunterAtlasData.Bounds b, double x, double z) { return x >= b.minX() && x <= b.maxX() && z >= b.minZ() && z <= b.maxZ(); }
    private static boolean intersects(HunterAtlasData.Bounds b, Hit hit) {
        return Math.max(hit.x1(), hit.x2()) >= b.minX() && Math.min(hit.x1(), hit.x2()) <= b.maxX()
            && Math.max(hit.z1(), hit.z2()) >= b.minZ() && Math.min(hit.z1(), hit.z2()) <= b.maxZ();
    }

    private static HunterAtlasData.Role branchRole(Source source, HunterAtlasData.Line line) {
        if (line.id().equals(source.followed())) {
            return HunterAtlasData.Role.ACTIVE;
        }
        if (source.fates().parked().contains(line.id())) {
            return HunterAtlasData.Role.PARKED;
        }
        if (source.fates().ended().contains(line.id()) || line.summary().state() == HunterAtlasData.State.CLOSED) {
            return HunterAtlasData.Role.EXPLORED;
        }
        return HunterAtlasData.Role.TO_EXPLORE;
    }

}
