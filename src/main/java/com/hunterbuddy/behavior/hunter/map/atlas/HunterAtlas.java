package com.hunterbuddy.behavior.hunter.map.atlas;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ConcurrentHashMap;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionCorridor;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionGrouping;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionPlanner;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.lang.ref.WeakReference;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongFunction;
import java.util.function.Predicate;

public final class HunterAtlas {
    private static final int SAVE_TICKS = 100;
    private static final int BLOCKS_PER_CHUNK = 16;
    public static final String EXIT_PREFIX = "exit:";
    static final String END_PREFIX = "end:";
    private final HunterAtlasFile file;
    private final HunterAtlasTerrain terrain;
    private final HunterAtlasForgotten forgotten;
    private HunterAtlasScene scenes = new HunterAtlasScene();
    private final Map<String, Double> branchWidths = new HashMap<>();
    private final Map<String, String> notes = new ConcurrentHashMap<>();
    private final List<HunterAtlasData.Bounds> watched = new ArrayList<>();
    private int fileKeysKnown = -1;
    private long sceneRevision;
    private long overlayRevision;
    private final HunterDimension dimension;
    private HunterAtlasOverlayLayers overlayCache;
    private Map<Long, long[]> flown = Map.of();
    private long flownRevision = -1;
    private long publishedRevision = -1;
    private long terrainRevision = -1;
    private long marksRevision;
    private long branchRevision;
    private final Map<String, Set<Long>> updatedBranchTiles = new HashMap<>();
    private long notesRevision;
    private HunterAtlasScene.Source sceneSource;
    private final Map<Long, HunterAtlasData.Tile> tiles = new HashMap<>();
    private final Map<Long, CompletableFuture<HunterAtlasData.Tile>> loading = new HashMap<>();
    private Set<Long> mcpTiles = Set.of();
    private final Set<Long> mcpOwned = new HashSet<>();
    private long mcpUntil;
    private final Map<Long, HunterAtlasData.Tile> dirty = new HashMap<>();
    private final Map<Long, Map<String, HunterAtlasData.Line>> queuedLines = new HashMap<>();
    private final Map<Long, Map<String, HunterAtlasData.Mark>> queuedMarks = new HashMap<>();
    private final Map<Long, Set<String>> queuedRemovals = new HashMap<>();
    private final Map<Long, Set<String>> removals = new HashMap<>();
    private final Map<String, List<Long>> flownLines = new HashMap<>();
    private WeakReference<HunterGrid> observedGrid = new WeakReference<>(null);
    private final Map<String, Signature> recorded = new HashMap<>();
    private final List<Save> saving = new ArrayList<>();
    private long savedAt;
    private Throwable failure;
    private CompletableFuture<Void> resetting = CompletableFuture.completedFuture(null);
    private String followed;
    private HunterAtlasData.Mark publishedEnd;
    private volatile HunterAtlasData.Activity activity = HunterAtlasData.Activity.IDLE;
    private volatile HunterAtlasData.Fates fates = HunterAtlasData.Fates.NONE;
    private volatile List<Long> returnPath = List.of();
    private volatile Set<Long> veil = Set.of();
    private volatile List<HunterAtlasTerrainTile.Rect> veilRects;
    private volatile HunterSelectionPlanner.Job<List<HunterAtlasTerrainTile.Rect>> veilJob;
    private String frontierLogged = "";
    private volatile Set<Long> visits = Set.of();
    private volatile LongFunction<String> botVisitText = cell -> null;
    private volatile HunterAtlasPlan otherLine = HunterAtlasPlan.NONE;
    private volatile HunterAtlasPlan plan = HunterAtlasPlan.NONE;
    private volatile HunterAtlasPlan ownPreview = HunterAtlasPlan.NONE;
    private volatile HunterAtlasPlan otherPreview = HunterAtlasPlan.NONE;
    private boolean routeDrop;

    private record Signature(List<Long> line, HunterAtlasData.Kind kind, HunterAtlasData.Summary summary) {}
    private record Save(CompletableFuture<Void> future, Map<Long, HunterAtlasData.Tile> batch, Map<Long, Set<String>> removals) {}

    HunterAtlas(HunterAtlasFile file, Path path, HunterDimension dimension) {
        this.dimension = dimension;
        this.file = file;
        terrain = new HunterAtlasTerrain(path, dimension);
        forgotten = new HunterAtlasForgotten(path);
    }

    public HunterAtlasTerrain terrain() { return terrain; }


    HunterAtlasScene.Frame scene(HunterAtlasData.Bounds bounds, double scale, boolean history, boolean overlay, int hidden) {
        return scenes.request(bounds, scale, history, overlay, hidden);
    }

    void update() {
        if (!resetting.isDone()) return;
        terrain.pump();
        poll();
        List<HunterAtlasData.Bounds> interests = scenes.interests();
        watched.addAll(interests);
        while (watched.size() > 8) watched.removeFirst();
        Set<Long> keys = file.keys();
        if (fileKeysKnown != keys.size() || !interests.isEmpty()) {
            for (long key : keys) if (watched.stream().anyMatch(bounds -> bounds.contains(key))) request(key);
            fileKeysKnown = keys.size();
        }
        if (sceneSource == null || publishedRevision != sceneRevision || terrainRevision != terrain.revision()) {
            publishedRevision = sceneRevision;
            terrainRevision = terrain.revision();
            long revision = sceneSource == null ? 0 : sceneSource.revision() + 1;
            sceneSource = new HunterAtlasScene.Source(revision, terrain.tiles(), List.copyOf(tiles.values()), followed, fates, returnPath, plan(), Map.copyOf(branchWidths), branchVersions());
        }
        scenes.update(sceneSource);
    }
    public String followed() { return followed; }
    void releaseFollow() { if (followed != null) sceneRevision++; followed = null; }
    public boolean unavailable() { return failure != null || file.failed() || terrain.failed(); }
    public HunterAtlasData.Activity activity() { return activity; }
    void activity(HunterAtlasData.Activity next) { activity = next; }
    void fates(HunterAtlasData.Fates next) { if (!fates.equals(next)) sceneRevision++; fates = next; }
    public void plan(HunterAtlasPlan next) {
        if (!plan.equals(next)) { sceneRevision++; overlayRevision++; }
        plan = next;
    }

    public void previewOfOwnSelection(HunterAtlasPlan next) {
        if (!ownPreview.equals(next)) { sceneRevision++; overlayRevision++; }
        ownPreview = next;
    }

    public void previewOfOtherSelection(HunterAtlasPlan next) {
        if (!otherPreview.equals(next)) { sceneRevision++; overlayRevision++; }
        otherPreview = next;
    }

    public void lineOfOtherDimension(HunterAtlasPlan next) {
        if (!otherLine.equals(next)) { sceneRevision++; overlayRevision++; }
        otherLine = next;
    }

    public boolean lineHere() { return !plan.blocks().isEmpty(); }

    List<HunterAtlasTerrainTile.Rect> veilRects() {
        List<HunterAtlasTerrainTile.Rect> rects = veilRects;
        if (rects != null) return rects;
        HunterSelectionPlanner.Job<List<HunterAtlasTerrainTile.Rect>> job = veilJob;
        if (job == null || !job.done()) return List.of();
        veilJob = null;
        try {
            veilRects = job.join();
        } catch (RuntimeException failure) {
            HunterBuddyAddon.LOG.warn("HunterBot VEIL_RECTS_FAILED reason=" + failure);
            return List.of();
        }
        return veilRects;
    }

    private void computeVeilRects(Set<Long> cells) {
        dropVeilRects();
        if (cells.isEmpty()) return;
        veilJob = HunterSelectionPlanner.submit(HunterSelectionPlanner.Lane.VEIL,
            () -> HunterAtlasOverlayLayers.tinted(HunterVeilRects.of(cells, HunterAtlasOverlayLayers.EVERYWHERE), HunterAtlasOverlayLayers.Layer.VEIL));
    }

    private void dropVeilRects() {
        HunterSelectionPlanner.Job<List<HunterAtlasTerrainTile.Rect>> job = veilJob;
        if (job != null) job.cancel();
        veilJob = null;
        veilRects = null;
    }

    Set<Long> veilCells() { return veil; }

    public HunterAtlasOverlayLayers overlayLayers() {
        if (overlayCache == null || overlayCache.revision() != overlayRevision) overlayCache = new HunterAtlasOverlayLayers(this, overlayRevision, plan(), flown);
        return overlayCache;
    }

    public HunterDimension dimension() { return dimension; }

    public boolean lineThere() { return !otherLine.blocks().isEmpty(); }

    public HunterAtlasPlan plan() {
        if (!plan.blocks().isEmpty()) return plan;
        if (!otherLine.blocks().isEmpty()) return otherLine;
        return ownPreview.blocks().isEmpty() ? otherPreview : ownPreview;
    }

    public boolean inCorridor(long cell) { return veil.contains(cell); }

    public int veilSize() { return veil.size(); }


    public Set<Long> visits() { return visits; }

    public void visits(Set<Long> next) { visits = frozen(next); }

    public LongFunction<String> botVisitText() { return botVisitText; }

    public void botVisitText(LongFunction<String> next) { botVisitText = next; }

    public void veil(LongSet next) {
        Set<Long> frozen = LongSets.unmodifiable(next);
        boolean changed = !veil.equals(frozen);
        veil = frozen;
        if (changed) {
            overlayRevision++;
            computeVeilRects(frozen);
        }
    }

    boolean frontierMarksChanged(String listed) {
        if (listed.equals(frontierLogged)) return false;
        frontierLogged = listed;
        return true;
    }

    static Set<Long> frozen(Set<Long> cells) { return LongSets.unmodifiable(new LongOpenHashSet(cells)); }
    void returnPath(List<Long> next) { if (!returnPath.equals(next)) sceneRevision++; returnPath = List.copyOf(next); }

    void observe(HunterGrid grid) {
        if (!resetting.isDone()) return;
        if (observedGrid.get() != grid) {
            flownLines.clear();
            flownRevision = -1;
            observedGrid = new WeakReference<>(grid);
        }
        if (grid.flownRevision() != flownRevision) {
            flownRevision = grid.flownRevision();
            flown = grid.flownBits();
            overlayRevision++;
        }
        followed = grid.trailMap().engaged();
        sceneRevision++;
        Set<String> frontiers = new HashSet<>();
        for (HunterFrontier frontier : grid.frontier().values()) frontiers.add(frontier.segment());
        for (HunterTrailMap.Branch branch : grid.trailMap().branches()) {
            branchWidths.put(branch.id(), branch.width());
            HunterAtlasData.State state = grid.traversed().contains(branch.id()) || flown(grid, branch) ? HunterAtlasData.State.CLOSED
                : frontiers.contains(branch.id()) ? HunterAtlasData.State.FRONTIER : HunterAtlasData.State.KNOWN;
            line(branch.id(), HunterAtlasData.Kind.BRANCH, branch.line(), state);
        }
        Set<String> junctions = new HashSet<>();
        for (HunterTrailMap.Junction junction : grid.trailMap().junctions()) junctions.add(junction.id());
        marks(HunterAtlasData.Marker.JUNCTION).stream().filter(mark -> !junctions.contains(mark.id())).forEach(this::unmark);
        for (HunterTrailMap.Junction junction : grid.trailMap().junctions()) mark(new HunterAtlasData.Mark(junction.id(), HunterAtlasData.Marker.JUNCTION, junction.cell()));
        for (HunterNode node : grid.nodes().values()) {
            if (node.score() > 0) mark(new HunterAtlasData.Mark(node.id(), HunterAtlasData.Marker.CANDIDATE, HunterCell.key(node.chunkX(), node.chunkZ())));
        }
        poll();
    }

    void end() { publishedEnd = null; followed = null; releaseStatus(); sceneRevision++; flush(); }
    private void releaseStatus() { activity = HunterAtlasData.Activity.IDLE; returnPath = List.of(); }

    void closedEnd(boolean confirmed, long cell) {
        if (confirmed && publishedEnd == null) {
            publishedEnd = new HunterAtlasData.Mark(END_PREFIX + HunterCell.x(cell) + "," + HunterCell.z(cell), HunterAtlasData.Marker.CLOSED, cell);
            mark(publishedEnd);
        } else if (!confirmed && publishedEnd != null) {
            unmark(publishedEnd);
            publishedEnd = null;
        }
    }

    void line(String id, HunterAtlasData.Kind kind, List<Long> points, HunterAtlasData.State state) {
        if (points.size() < 2) return;
        HunterAtlasData.Summary summary = new HunterAtlasData.Summary(HunterPolyline.length(points) * BLOCKS_PER_CHUNK, state);
        List<Long> compact = HunterPolyline.simplify(points);
        Signature signature = new Signature(compact, kind, summary);
        if (signature.equals(recorded.get(id))) return;
        recorded.put(id, signature);
        Map<Long, List<List<Long>>> pieces = HunterAtlasMarks.split(compact);
        for (var piece : pieces.entrySet()) {
            List<List<List<Long>>> levels = new ArrayList<>();
            for (double tolerance : HunterAtlasData.DETAIL_CHUNKS) levels.add(piece.getValue().stream().map(line -> HunterPolyline.simplify(line, tolerance)).toList());
            queuedLines.computeIfAbsent(piece.getKey(), key -> new HashMap<>()).put(id, new HunterAtlasData.Line(id, kind, List.copyOf(levels), summary));
            request(piece.getKey());
        }
    }

    void note(String id, String text) { if (!text.equals(notes.put(id, text))) notesRevision++; }

    public String note(String id) { return notes.getOrDefault(id, ""); }

    public long notesRevision() { return notesRevision; }

    private Map<String, Double> branchVersions() {
        var versions = new HashMap<>(file.versions());
        versions.replaceAll((id, length) -> recorded.containsKey(id) ? recorded.get(id).summary().blocks() : length);
        return Map.copyOf(versions);
    }

    private void eachSelected(Collection<String> ids, java.util.function.BiConsumer<Long, HunterAtlasData.Line> consumer) {
        var versions = branchVersions();
        for (String id : ids) {
            Collection<Long> keys = updatedBranchTiles.get(id);
            if (keys == null) keys = file.branchTiles(id);
            for (long key : keys) {
                var tile = tiles.get(key);
                var lines = tile == null ? file.savedBranches().get(key) : tile.lines();
                if (lines == null) continue;
                var line = lines.get(id);
                if (line != null && line.kind() == HunterAtlasData.Kind.BRANCH && HunterAtlasMarks.current(line, versions)) {
                    consumer.accept(key, line);
                }
            }
        }
    }

    private void eachBranch(java.util.function.LongPredicate include, java.util.function.BiConsumer<Long, HunterAtlasData.Line> consumer) {
        var versions = branchVersions();
        file.savedBranches().forEach((key, lines) -> {
            if (!include.test(key) || tiles.containsKey(key)) return;
            for (var line : lines.values()) if (HunterAtlasMarks.current(line, versions)) consumer.accept(key, line);
        });
        tiles.forEach((key, tile) -> {
            if (!include.test(key)) return;
            for (var line : tile.lines().values()) {
                if (line.kind() == HunterAtlasData.Kind.BRANCH && HunterAtlasMarks.current(line, versions)) consumer.accept(key, line);
            }
        });
    }

    public List<HunterAtlasData.Line> matchingBranches(HunterAtlasData.Bounds area, Predicate<HunterAtlasData.Line> matches) {
        var bounds = new HunterAtlasData.Bounds(area.minX() - 1, area.minZ() - 1, area.maxX() + 1, area.maxZ() + 1);
        Map<String, HunterAtlasData.Line> selected = new LinkedHashMap<>();
        eachBranch(bounds::contains, (key, line) -> {
            if (!selected.containsKey(line.id()) && matches.test(line)) selected.put(line.id(), line);
        });
        return List.copyOf(selected.values());
    }

    public List<String> distinctSelection(List<String> ids) {
        int margin = (int) Math.ceil(2 * HunterAtlasData.DETAIL_CHUNKS[0]);
        return new HunterSelectionGrouping(margin, terrain::trailAt).distinct(ids, selectionPaths(new HashSet<>(ids)));
    }

    public Map<String, HunterTrailMap.Branch> selectionPaths(Set<String> ids) {
        Map<String, List<HunterAtlasMarks.Piece>> pieces = new HashMap<>();
        eachSelected(ids, (key, line) -> {
            var parts = pieces.computeIfAbsent(line.id(), ignored -> new ArrayList<>());
            for (var points : line.levels().getFirst()) parts.add(new HunterAtlasMarks.Piece(key, points));
        });
        Map<String, HunterTrailMap.Branch> paths = new HashMap<>();
        pieces.forEach((id, parts) -> {
            List<Long> line = HunterAtlasMarks.join(parts);
            if (line.size() >= 2) paths.put(id, new HunterTrailMap.Branch(id, null, line, width(id)));
        });
        return Map.copyOf(paths);
    }

    public Set<Long> lineRegions(Collection<String> ids) {
        Set<Long> regions = new HashSet<>();
        eachSelected(ids, (key, line) -> regions.add(key));
        return regions;
    }

    public long branchRevision() { return branchRevision * 2 + (file.savedBranches().isEmpty() ? 0 : 1); }

    public int loaded() { return tiles.size(); }

    public double width(String id) { return branchWidths.getOrDefault(id, 0.0); }
    public Double mcpWidth(String id) { return branchWidths.get(id); }

    public int mcpRequest(double x, double z, int radius) { return mcpRequest(x, z, radius, System.nanoTime()); }

    int mcpRequest(double x, double z, int radius, long now) {
        mcpPump(now);
        Set<Long> next = new HashSet<>();
        int size = HunterAtlasData.REGION_CHUNKS;
        for (int tx = (int) Math.floor((x - radius) / size); tx <= (int) Math.floor((x + radius) / size); tx++) {
            for (int tz = (int) Math.floor((z - radius) / size); tz <= (int) Math.floor((z + radius) / size); tz++) next.add(HunterCell.key(tx, tz));
        }
        return mcpHold(next, now);
    }

    public int mcpRequestAll() {
        long now = System.nanoTime();
        mcpPump(now);
        return mcpHold(file.keys(), now);
    }

    private int mcpHold(Set<Long> next, long now) {
        mcpUntil = now + TimeUnit.SECONDS.toNanos(60);
        mcpTiles = Set.copyOf(next);
        mcpPrune();
        for (long key : mcpTiles) {
            if (!tiles.containsKey(key) && !loading.containsKey(key)) mcpOwned.add(key);
            request(key);
        }
        return (int) mcpTiles.stream().filter(loading::containsKey).count();
    }

    void mcpPump(long now) {
        if (mcpUntil == 0) return;
        poll();
        if (now >= mcpUntil) mcpRelease();
    }

    void mcpRelease() {
        mcpUntil = 0;
        mcpTiles = Set.of();
        mcpPrune();
    }

    private void mcpPrune() {
        for (long key : Set.copyOf(mcpOwned)) {
            if (mcpTiles.contains(key)) continue;
            boolean retained = watched.stream().anyMatch(bounds -> bounds.contains(key)) || dirty.containsKey(key)
                || queuedLines.containsKey(key) || queuedMarks.containsKey(key) || queuedRemovals.containsKey(key) || removals.containsKey(key)
                || saving.stream().anyMatch(save -> save.batch().containsKey(key));
            if (!retained) {
                loading.remove(key);
                if (tiles.remove(key) != null) { sceneRevision++; marksRevision++; }
            }
            mcpOwned.remove(key);
        }
    }
    public HunterGrid mcpGrid() { return observedGrid.get(); }
    public List<HunterAtlasData.Line> mcpLines() {
        Map<String, HunterAtlasData.Line> result = new LinkedHashMap<>();
        for (HunterAtlasData.Tile tile : tiles.values()) result.putAll(tile.lines());
        queuedLines.values().forEach(result::putAll);
        return List.copyOf(result.values());
    }

    public List<HunterAtlasData.Line> mcpPieces() {
        Map<Long, Map<String, HunterAtlasData.Line>> merged = new HashMap<>();
        tiles.forEach((key, tile) -> merged.computeIfAbsent(key, ignored -> new LinkedHashMap<>()).putAll(tile.lines()));
        queuedLines.forEach((key, lines) -> merged.computeIfAbsent(key, ignored -> new LinkedHashMap<>()).putAll(lines));
        List<HunterAtlasData.Line> pieces = new ArrayList<>();
        merged.values().forEach(lines -> pieces.addAll(lines.values()));
        return List.copyOf(pieces);
    }

    public long marksRevision() { return marksRevision; }

    void mark(HunterAtlasData.Mark mark) {
        if (forgotten.hides(mark)) return;
        long tile = HunterAtlasData.tile(mark.cell());
        String key = HunterAtlasMarks.key(mark);
        Set<String> gone = queuedRemovals.get(tile);
        boolean restored = gone != null && gone.remove(key);
        HunterAtlasData.Mark queued = queuedMarks.computeIfAbsent(tile, ignored -> new HashMap<>()).put(key, mark);
        if (restored || !mark.equals(shown(tile, key, queued))) marksRevision++;
        request(tile);
    }

    private HunterAtlasData.Mark shown(long tile, String key, HunterAtlasData.Mark queued) {
        if (queued != null) return queued;
        HunterAtlasData.Tile loaded = tiles.get(tile);
        return loaded == null ? null : loaded.marks().get(key);
    }

    void forget(Collection<Long> cells) {
        forgotten.add(cells);
        marks().stream().filter(forgotten::hides).forEach(this::unmark);
        flush();
    }

    void dropRouteMarks() {
        forgotten.clear();
        returnPath(List.of());
        routeDrop = true;
        for (long key : keys()) {
            request(key);
            HunterAtlasData.Tile tile = tiles.get(key);
            if (tile != null) dropRouteMarks(key, tile);
        }
        queuedMarks.values().forEach(queued -> queued.values().removeIf(HunterAtlasMarks::route));
        marksRevision++;
        if (loading.isEmpty()) routeDrop = false;
        poll();
    }

    void unmark(HunterAtlasData.Mark mark) {
        marksRevision++;
        long tile = HunterAtlasData.tile(mark.cell());
        String key = HunterAtlasMarks.key(mark);
        Map<String, HunterAtlasData.Mark> queued = queuedMarks.get(tile);
        if (queued != null) queued.remove(key);
        queuedRemovals.computeIfAbsent(tile, ignored -> new HashSet<>()).add(key);
        request(tile);
    }

    public List<HunterAtlasData.Mark> marks() {
        Map<String, HunterAtlasData.Mark> found = new LinkedHashMap<>();
        for (HunterAtlasData.Tile tile : tiles.values()) tile.marks().values().forEach(mark -> found.put(HunterAtlasMarks.key(mark), mark));
        for (Map<String, HunterAtlasData.Mark> queued : queuedMarks.values()) queued.values().forEach(mark -> found.put(HunterAtlasMarks.key(mark), mark));
        return new ArrayList<>(found.values());
    }

    public List<HunterAtlasData.Mark> marks(HunterAtlasData.Marker marker) { return marks().stream().filter(mark -> mark.marker() == marker).toList(); }

    public HunterAtlasData.Bounds bounds() {
        Set<Long> keys = keys();
        if (keys.isEmpty()) return terrain.bounds();
        double minX = keys.stream().mapToInt(HunterCell::x).min().orElseThrow() * (double) HunterAtlasData.REGION_CHUNKS;
        double minZ = keys.stream().mapToInt(HunterCell::z).min().orElseThrow() * (double) HunterAtlasData.REGION_CHUNKS;
        double maxX = (keys.stream().mapToInt(HunterCell::x).max().orElseThrow() + 1.0) * HunterAtlasData.REGION_CHUNKS;
        double maxZ = (keys.stream().mapToInt(HunterCell::z).max().orElseThrow() + 1.0) * HunterAtlasData.REGION_CHUNKS;
        HunterAtlasData.Bounds cells = terrain.bounds();
        return cells == null ? new HunterAtlasData.Bounds(minX, minZ, maxX, maxZ)
            : new HunterAtlasData.Bounds(Math.min(minX, cells.minX()), Math.min(minZ, cells.minZ()), Math.max(maxX, cells.maxX()), Math.max(maxZ, cells.maxZ()));
    }

    void saveIfDue(long tick) { if (tick - savedAt >= SAVE_TICKS) { savedAt = tick; flush(); } }

    void flush() {
        if (!resetting.isDone()) return;
        poll();
        Map<Long, HunterAtlasData.Tile> batch = new HashMap<>(dirty);
        Map<Long, Set<String>> gone = new HashMap<>();
        removals.forEach((key, keys) -> gone.computeIfAbsent(key, ignored -> new HashSet<>()).addAll(keys));
        queuedRemovals.forEach((key, keys) -> gone.computeIfAbsent(key, ignored -> new HashSet<>()).addAll(keys));
        Set<Long> queued = new HashSet<>(queuedLines.keySet());
        queued.addAll(queuedMarks.keySet());
        queued.addAll(queuedRemovals.keySet());
        for (long key : queued) {
            HunterAtlasData.Tile existing = batch.getOrDefault(key, HunterAtlasData.Tile.empty());
            Map<String, HunterAtlasData.Line> lines = new HashMap<>(existing.lines());
            Map<String, HunterAtlasData.Mark> marks = new HashMap<>(existing.marks());
            lines.putAll(queuedLines.getOrDefault(key, Map.of()));
            marks.keySet().removeAll(queuedRemovals.getOrDefault(key, Set.of()));
            marks.putAll(queuedMarks.getOrDefault(key, Map.of()));
            batch.put(key, new HunterAtlasData.Tile(lines, marks));
        }
        if (batch.isEmpty()) return;
        dirty.clear();
        removals.clear();
        batch = Map.copyOf(batch);
        Map<Long, Set<String>> removed = new HashMap<>();
        gone.forEach((key, keys) -> removed.put(key, Set.copyOf(keys)));
        saving.add(new Save(file.save(batch, Map.copyOf(removed)), batch, Map.copyOf(removed)));
    }

    CompletableFuture<Void> reset() {
        mcpRelease();
        forgotten.clear();
        branchRevision++;
        updatedBranchTiles.clear();
        tiles.clear(); loading.clear(); dirty.clear(); queuedLines.clear(); queuedMarks.clear(); recorded.clear(); saving.clear(); sceneRevision++; marksRevision++;
        queuedRemovals.clear(); removals.clear(); flownLines.clear();
        observedGrid = new WeakReference<>(null);
        failure = null;
        followed = null;
        publishedEnd = null;
        branchWidths.clear();
        notes.clear();
        watched.clear();
        fileKeysKnown = -1;
        releaseStatus();
        fates = HunterAtlasData.Fates.NONE;
        veil = Set.of();
        dropVeilRects();
        visits = Set.of();
        botVisitText = cell -> null;
        plan = HunterAtlasPlan.NONE;
        overlayRevision++;
        otherLine = HunterAtlasPlan.NONE;
        ownPreview = HunterAtlasPlan.NONE;
        otherPreview = HunterAtlasPlan.NONE;
        scenes = new HunterAtlasScene();
        sceneSource = null;
        publishedRevision = -1;
        terrainRevision = -1;
        resetting = CompletableFuture.allOf(file.clear(), terrain.reset());
        saving.add(new Save(resetting, Map.of(), Map.of()));
        return resetting;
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
            try {
                HunterAtlasData.Tile tile = item.getValue().join();
                tiles.put(item.getKey(), tile);
                sceneRevision++; marksRevision++;
                dropLegacyMarks(item.getKey(), tile);
                dropForgottenMarks(item.getKey(), tile);
                if (routeDrop) dropRouteMarks(item.getKey(), tile);
            }
            catch (RuntimeException ex) { failure = ex; }
            loading.remove(item.getKey());
        }
        if (loading.isEmpty()) routeDrop = false;
        Set<Long> changed = new HashSet<>(queuedLines.keySet());
        changed.addAll(queuedMarks.keySet());
        changed.addAll(queuedRemovals.keySet());
        for (long key : changed) {
            HunterAtlasData.Tile tile = tiles.get(key);
            if (tile == null) continue;
            Set<String> gone = queuedRemovals.getOrDefault(key, Set.of());
            Map<String, HunterAtlasData.Line> lines = new HashMap<>(tile.lines());
            Map<String, HunterAtlasData.Mark> marks = new HashMap<>(tile.marks());
            lines.putAll(queuedLines.getOrDefault(key, Map.of()));
            marks.keySet().removeAll(gone);
            marks.putAll(queuedMarks.getOrDefault(key, Map.of()));
            HunterAtlasData.Tile next = new HunterAtlasData.Tile(lines, marks);
            if (!next.lines().equals(tile.lines())) {
                for (var line : queuedLines.getOrDefault(key, Map.of()).values()) {
                    if (line.kind() != HunterAtlasData.Kind.BRANCH) continue;
                    updatedBranchTiles.computeIfAbsent(line.id(), id -> new HashSet<>(file.branchTiles(id))).add(key);
                    branchRevision++;
                }
            }
            if (!next.equals(tile)) { tiles.put(key, next); dirty.put(key, next); sceneRevision++; marksRevision++; }
            if (!gone.isEmpty()) removals.computeIfAbsent(key, ignored -> new HashSet<>()).addAll(gone);
            queuedLines.remove(key); queuedMarks.remove(key); queuedRemovals.remove(key);
        }
        for (Save save : List.copyOf(saving)) if (save.future().isDone()) {
            try { save.future().join(); }
            catch (RuntimeException ex) {
                failure = ex;
                save.batch().forEach(dirty::putIfAbsent);
                save.removals().forEach((key, keys) -> removals.computeIfAbsent(key, ignored -> new HashSet<>()).addAll(keys));
            }
            saving.remove(save);
        }
    }

    private void dropLegacyMarks(long key, HunterAtlasData.Tile tile) {
        for (var entry : tile.marks().entrySet()) {
            if (HunterAtlasMarks.legacy(entry.getValue())) queuedRemovals.computeIfAbsent(key, ignored -> new HashSet<>()).add(entry.getKey());
        }
    }

    private void dropForgottenMarks(long key, HunterAtlasData.Tile tile) {
        for (var entry : tile.marks().entrySet()) {
            if (forgotten.hides(entry.getValue())) queuedRemovals.computeIfAbsent(key, ignored -> new HashSet<>()).add(entry.getKey());
        }
    }

    private void dropRouteMarks(long key, HunterAtlasData.Tile tile) {
        for (var entry : tile.marks().entrySet()) {
            if (HunterAtlasMarks.route(entry.getValue())) queuedRemovals.computeIfAbsent(key, ignored -> new HashSet<>()).add(entry.getKey());
        }
    }

    private boolean flown(HunterGrid grid, HunterTrailMap.Branch branch) {
        if (branch.line().equals(flownLines.get(branch.id()))) return true;
        boolean flown = branch.line().stream().allMatch(cell -> grid.trailMap().followed(cell, branch.width()));
        if (flown) flownLines.put(branch.id(), branch.line());
        return flown;
    }
}
