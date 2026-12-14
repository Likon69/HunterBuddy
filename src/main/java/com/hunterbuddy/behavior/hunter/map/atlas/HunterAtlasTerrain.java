package com.hunterbuddy.behavior.hunter.map.atlas;

import com.google.gson.Gson;
import com.google.gson.stream.JsonReader;
import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGridBits;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterCellKnowledge;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import it.unimi.dsi.fastutil.longs.Long2ObjectMaps;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public final class HunterAtlasTerrain {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "hunter-atlas-terrain");
        thread.setDaemon(true);
        return thread;
    });
    private static final int IMPORT_BATCH = 4;
    private static final int IMPORT_ATTEMPTS = 3;
    private static final long IMPORT_RETRY_DELAY_NANOS = TimeUnit.SECONDS.toNanos(5);
    private final HunterAtlasTerrainFile file;
    private final Path atlasPath;
    private final HunterDimension dimension;
    private final Map<Long, HunterAtlasTerrainTile> tiles = new ConcurrentHashMap<>();
    private final Map<Long, Capture> pending = new ConcurrentHashMap<>();
    private final Map<Long, Stamp> captured = new HashMap<>();
    private final Queue<Long> captureQueue = new ArrayDeque<>();
    private final Set<Long> queued = new HashSet<>();
    private final Set<Long> live = ConcurrentHashMap.newKeySet();
    private final Map<Long, HunterRegion> loadedOnly = new HashMap<>();
    private volatile Map<Long, HunterAtlasTerrainTile> published = Map.of();
    private final Queue<RegionImport> imports = new PriorityQueue<>(Comparator.comparingLong(RegionImport::retryAt));
    private final Map<Long, HunterGridBits.Entry> bits = new HashMap<>();
    private final AtomicBoolean busy = new AtomicBoolean();
    private volatile boolean ready;
    private volatile boolean resetting;
    private volatile boolean failed;
    private volatile long revision;
    private boolean changed;
    private boolean saveFailed;
    private volatile HunterAtlasData.Bounds bounds;
    private HunterGrid observed;

    private record Stamp(HunterRegion region, long revision, long receipt) {}
    private record Capture(byte[] cells, byte[] ages) {}
    private record RegionImport(Path path, int attempts, long retryAt) {}

    HunterAtlasTerrain(Path atlasPath, HunterDimension dimension) {
        this.atlasPath = atlasPath;
        this.dimension = dimension;
        file = new HunterAtlasTerrainFile(atlasPath);
        WORKER.execute(this::load);
    }

    long revision() { return revision; }
    boolean failed() { return failed; }
    HunterAtlasData.Bounds bounds() { return bounds; }
    Map<Long, HunterAtlasTerrainTile> tiles() { return published; }
    public int tileCount() { return published.size(); }
    public boolean loading() { return !ready || revision == 0 && busy.get(); }
    public boolean importing() { return !ready || !imports.isEmpty(); }

    public boolean trailAt(long cell) {
        HunterAtlasTerrainTile tile = published.get(HunterRegion.key(HunterCell.x(cell), HunterCell.z(cell)));
        return tile != null && HunterAtlasTerrainTile.isTrail(tile.cell(HunterRegion.indexOf(HunterCell.x(cell), HunterCell.z(cell))));
    }

    public Set<Long> flownChunks(int minX, int minZ, int maxX, int maxZ) {
        Set<Long> flown = new HashSet<>();
        for (HunterAtlasTerrainTile tile : published.values()) {
            int originX = HunterCell.x(tile.key()) * HunterRegion.CHUNKS, originZ = HunterCell.z(tile.key()) * HunterRegion.CHUNKS;
            if (originX > maxX || originX + HunterRegion.CHUNKS - 1 < minX || originZ > maxZ || originZ + HunterRegion.CHUNKS - 1 < minZ) continue;
            for (int index = 0; index < HunterRegion.CHUNKS * HunterRegion.CHUNKS; index++) {
                int x = originX + index % HunterRegion.CHUNKS, z = originZ + index / HunterRegion.CHUNKS;
                if (tile.cell(index) == HunterAtlasTerrainTile.FLOWN && x >= minX && x <= maxX && z >= minZ && z <= maxZ) flown.add(HunterCell.key(x, z));
            }
        }
        return flown;
    }

    void observe(HunterGrid grid, HunterRoute route, int x, int z, int radius, long tick) {
        if (resetting || grid == null) return;
        if (observed != grid) { captured.clear(); captureQueue.clear(); queued.clear(); loadedOnly.clear(); observed = grid; }
        if (tick % HunterAtlasMaps.OBSERVE_TICKS == 0) {
            int minX = Math.floorDiv(x - radius, 32), maxX = Math.floorDiv(x + radius, 32);
            int minZ = Math.floorDiv(z - radius, 32), maxZ = Math.floorDiv(z + radius, 32);
            loadedOnly.entrySet().removeIf(entry -> HunterCell.x(entry.getKey()) < minX || HunterCell.x(entry.getKey()) > maxX
                || HunterCell.z(entry.getKey()) < minZ || HunterCell.z(entry.getKey()) > maxZ);
            Map<Long, HunterRegion> visible = new HashMap<>(grid.regions());
            for (int rx = minX; rx <= maxX; rx++) for (int rz = minZ; rz <= maxZ; rz++) {
                long key = HunterCell.key(rx, rz);
                if (!visible.containsKey(key)) visible.put(key, loadedOnly.computeIfAbsent(key, ignored -> new HunterRegion(HunterCell.x(key), HunterCell.z(key))));
            }
            for (Map.Entry<Long, HunterRegion> entry : visible.entrySet()) {
                HunterRegion region = entry.getValue();
                boolean local = region.x() >= Math.floorDiv(x - radius, 32) && region.x() <= Math.floorDiv(x + radius, 32)
                    && region.z() >= Math.floorDiv(z - radius, 32) && region.z() <= Math.floorDiv(z + radius, 32);
                Stamp stamp = new Stamp(region, region.changes().revision(), local ? grid.perceptionRevision() : -1);
                if (!stamp.equals(captured.get(entry.getKey())) && queued.add(entry.getKey())) captureQueue.add(entry.getKey());
            }
        }
        Long key = captureQueue.poll();
        if (key != null) {
            queued.remove(key);
            HunterRegion region = grid.regions().get(key);
            if (region == null) region = loadedOnly.get(key);
            if (region != null) capture(grid, route, region, key, x, z, radius);
        }
        pump();
    }

    private void capture(HunterGrid grid, HunterRoute route, HunterRegion region, long key, int x, int z, int radius) {
        byte[] cells = new byte[32 * 32];
        byte[] ages = new byte[32 * 32];
        for (int index = 0; index < cells.length; index++) {
            int cx = region.x() * 32 + index % 32, cz = region.z() * 32 + index / 32;
            long cell = HunterCell.key(cx, cz);
            HunterCell remembered = region.cell(cx, cz);
            ChunkEra era = remembered == null ? ChunkEra.UNSEEN : remembered.era();
            if (route != null && grid.isLoaded(cell)) {
                HunterCellKnowledge loaded = route.navigation().knowledge(grid, dimension, cell);
                era = switch (route.navigation().trailChunks().shownSource(loaded, dimension, cell)) {
                    case XAERO_OLD -> ChunkEra.OLD_112;
                    case XAERO_STORED -> ChunkEra.MODERN_STORED;
                    case XAERO_FRESH -> ChunkEra.MODERN_FRESH_MINE;
                    default -> remembered == null ? loaded.era() : remembered.era();
                };
            }
            if (era == ChunkEra.UNSEEN) continue;
            boolean trail = era.trail();
            cells[index] = !trail ? HunterAtlasTerrainTile.OUTSIDE
                : grid.wasFlown(cell) || remembered != null && remembered.has(HunterCell.VISITED) ? HunterAtlasTerrainTile.FLOWN
                : grid.wasReceived(cell) ? HunterAtlasTerrainTile.COVERED : HunterAtlasTerrainTile.TRAIL;
            ages[index] = HunterAtlasTerrainTile.age(era);
        }
        live.add(key);
        pending.put(key, new Capture(cells, ages));
        boolean local = region.x() >= Math.floorDiv(x - radius, 32) && region.x() <= Math.floorDiv(x + radius, 32)
            && region.z() >= Math.floorDiv(z - radius, 32) && region.z() <= Math.floorDiv(z + radius, 32);
        captured.put(key, new Stamp(region, region.changes().revision(), local ? grid.perceptionRevision() : -1));
    }

    public void forgetExplored(HunterGridBits.Rect zone) {
        WORKER.execute(() -> {
            for (HunterAtlasTerrainTile tile : List.copyOf(tiles.values())) {
                byte[] lowered = HunterAtlasTerrainTile.forgotten(tile.key(), tile.cells(), zone);
                if (lowered == null) continue;
                tiles.put(tile.key(), new HunterAtlasTerrainTile(tile.key(), lowered, tile.ages()));
                changed = true;
                if (!saveFailed) {
                    try { file.save(tile.key(), lowered); }
                    catch (IOException ex) { saveFailed = true; }
                }
            }
            publishSnapshot();
        });
    }

    void pump() {
        if (resetting || !ready || !busy.compareAndSet(false, true)) return;
        WORKER.execute(() -> {
            try {
                for (Map.Entry<Long, Capture> entry : List.copyOf(pending.entrySet())) {
                    if (pending.remove(entry.getKey(), entry.getValue())) publish(entry.getKey(), entry.getValue(), true);
                }
                for (int count = 0; count < IMPORT_BATCH && !imports.isEmpty(); count++) {
                    RegionImport next = imports.peek();
                    if (next.attempts() > 0 && System.nanoTime() - next.retryAt() < 0) break;
                    importRegion(imports.remove());
                }
            } catch (RuntimeException ex) { failed = true; }
            finally { publishSnapshot(); busy.set(false); }
        });
    }

    CompletableFuture<Void> reset() {
        resetting = true;
        ready = false;
        pending.clear();
        captured.clear();
        captureQueue.clear();
        queued.clear();
        live.clear();
        loadedOnly.clear();
        observed = null;
        published = Map.of();
        revision++;
        return CompletableFuture.runAsync(() -> {
            try {
                imports.clear();
                bits.clear();
                tiles.clear();
                bounds = null;
                changed = true;
                failed = false;
                saveFailed = false;
                file.clear();
            } catch (IOException ex) {
                failed = true;
                throw new CompletionException(ex);
            } finally {
                publishSnapshot();
                ready = true;
                resetting = false;
            }
        }, WORKER);
    }

    private void load() {
        try { file.load().forEach((key, cells) -> publish(key, new Capture(cells, new byte[cells.length]), false)); }
        catch (IOException | RuntimeException ex) { failed = true; }
        file.loadAges().forEach(this::overlay);
        if (!file.importsAllowed()) { publishSnapshot(); ready = true; return; }
        Gson gson = new Gson();
        Path bitsPath = atlasPath.resolveSibling("bits-" + dimension.name() + ".json");
        if (Files.exists(bitsPath)) {
            try (var reader = Files.newBufferedReader(bitsPath)) {
                HunterGridBits saved = gson.fromJson(reader, HunterGridBits.class);
                if (saved != null) for (HunterGridBits.Entry entry : saved.regions()) bits.put(entry.key(), entry);
            } catch (IOException | RuntimeException ex) { bits.clear(); }
        }
        Path regions = atlasPath.getParent().resolve(dimension.name());
        if (Files.isDirectory(regions)) {
            try (var paths = Files.list(regions)) { paths.filter(path -> path.getFileName().toString().matches("-?\\d+_-?\\d+\\.json")).sorted().forEach(path
                -> imports.add(new RegionImport(path, 0, Long.MIN_VALUE))); }
            catch (IOException ex) { imports.clear(); }
        }
        publishSnapshot();
        ready = true;
    }

    private void overlay(long key, byte[] ages) {
        HunterAtlasTerrainTile tile = tiles.get(key);
        if (tile == null) return;
        tiles.put(key, new HunterAtlasTerrainTile(key, tile.cells(), ages));
        changed = true;
    }

    private void importRegion(RegionImport importing) {
        Path path = importing.path();
        try (JsonReader reader = new JsonReader(Files.newBufferedReader(path))) {
            Integer x = null, z = null;
            short[] states = null;
            Gson gson = new Gson();
            reader.beginObject();
            while (reader.hasNext()) {
                switch (reader.nextName()) {
                    case "x" -> x = reader.nextInt();
                    case "z" -> z = reader.nextInt();
                    case "states" -> states = gson.fromJson(reader, short[].class);
                    default -> reader.skipValue();
                }
            }
            reader.endObject();
            if (x == null || z == null || states == null || states.length != 1024) throw new IOException("Invalid region coordinates or states");
            long key = HunterCell.key(x, z);
            HunterAtlasTerrainTile current = tiles.get(key);
            byte[] existing = current == null || !live.contains(key) ? null : current.cells();
            byte[] cells = new byte[1024];
            byte[] ages = new byte[1024];
            HunterGridBits.Entry saved = bits.get(key);
            ChunkEra[] eras = ChunkEra.values();
            for (int index = 0; index < cells.length; index++) {
                int packed = states[index] & 0xffff;
                int kind = packed & 7;
                if (kind == 0 || kind > eras.length || eras[kind - 1] == ChunkEra.UNSEEN) continue;
                boolean flown = (packed >> 8 & HunterCell.VISITED) != 0 || saved != null && bit(saved.flown(), index);
                boolean received = saved != null && bit(saved.received(), index);
                cells[index] = !eras[kind - 1].trail() ? HunterAtlasTerrainTile.OUTSIDE : flown ? HunterAtlasTerrainTile.FLOWN
                    : received ? HunterAtlasTerrainTile.COVERED : HunterAtlasTerrainTile.TRAIL;
                ages[index] = HunterAtlasTerrainTile.age(eras[kind - 1]);
            }
            if (existing != null) for (int index = 0; index < cells.length; index++) if (existing[index] != HunterAtlasTerrainTile.UNKNOWN) cells[index] = existing[index];
            publish(key, new Capture(cells, ages), true);
        } catch (IOException | RuntimeException ex) {
            int attempts = importing.attempts() + 1;
            if (attempts < IMPORT_ATTEMPTS) imports.add(new RegionImport(path, attempts, System.nanoTime() + IMPORT_RETRY_DELAY_NANOS));
            else HunterBuddyAddon.LOG.info("HunterBot TERRAIN_REGION_IMPORT_ABANDONED file=" + path + " attempts=" + attempts + " reason=" + ex.getMessage());
        }
    }

    private static boolean bit(long[] words, int index) { return (words[index / 64] & 1L << index % 64) != 0; }

    private void publishSnapshot() {
        if (!changed) return;
        published = Long2ObjectMaps.unmodifiable(new Long2ObjectOpenHashMap<>(tiles));
        revision++;
        changed = false;
    }

    private void publish(long key, Capture next, boolean save) {
        HunterAtlasTerrainTile previous = tiles.get(key);
        byte[] merged = next.cells().clone();
        byte[] mergedAges = next.ages().clone();
        boolean cellsChanged = true;
        if (previous != null) {
            HunterAtlasTerrainTile.merge(merged, mergedAges, previous);
            cellsChanged = !Arrays.equals(previous.cells(), merged);
            if (!cellsChanged && Arrays.equals(previous.ages(), mergedAges)) return;
        }
        if (previous == null) {
            boolean known = false;
            for (byte cell : merged) if (cell != HunterAtlasTerrainTile.UNKNOWN) { known = true; break; }
            if (!known) return;
        }
        tiles.put(key, new HunterAtlasTerrainTile(key, merged, mergedAges));
        double x = HunterCell.x(key) * 32.0, z = HunterCell.z(key) * 32.0;
        HunterAtlasData.Bounds current = bounds;
        bounds = current == null ? new HunterAtlasData.Bounds(x, z, x + 32, z + 32)
            : new HunterAtlasData.Bounds(Math.min(current.minX(), x), Math.min(current.minZ(), z), Math.max(current.maxX(), x + 32), Math.max(current.maxZ(), z + 32));
        changed = true;
        if (save && !saveFailed) {
            try { if (cellsChanged) file.save(key, merged); }
            catch (IOException ex) { saveFailed = true; }
            file.saveAges(key, mergedAges);
        }
    }
}
