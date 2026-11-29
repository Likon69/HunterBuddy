package com.hunterbuddy.behavior.hunter.perception.chunks;

import com.hunterbuddy.behavior.hunter.journal.trace.HunterDiagnostics;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterCellClusters;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegionMemory;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.route.composition.HunterWorldSession;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterExploration;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterOwnPassages;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTuning;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterTopology;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterTopologyResult;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public final class HunterAnalysis implements AutoCloseable {
    private final HunterSettings settings;
    private final Consumer<String> log;
    private final HunterWorldSession world;
    private final HunterRegionMemory regions;
    private final HunterExploration exploration = new HunterExploration();
    private final HunterOwnPassages ownPassages = new HunterOwnPassages();
    private final HunterCellClusters clusters = new HunterCellClusters();
    private final ExecutorService analyzer = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "hunter-topology");
        thread.setDaemon(true);
        return thread;
    });
    private final Deque<Window> windows = new ArrayDeque<>();
    private final Set<Window> queued = new HashSet<>();
    private final Map<HunterDimension, Long> lastTrace = new EnumMap<>(HunterDimension.class);
    private Future<HunterTopologyResult> analysis;
    private Window analyzing;
    private long lastAnalysis;
    private long analysisStartedAt;
    private final HunterActivityWatch activity;
    private HunterActivityWatch.Reading windowReading;

    public HunterAnalysis(HunterSettings settings, Consumer<String> log, HunterWorldSession world, HunterRegionMemory regions) {
        this.settings = settings;
        this.log = log;
        this.world = world;
        this.regions = regions;
        activity = new HunterActivityWatch(log);
    }

    public void clearTrace() { lastTrace.clear(); }
    public void clearWindows() { windows.clear(); queued.clear(); }

    public void trace(int x, int z) {
        HunterGrid grid = regions.grid();
        long key = HunterCell.key(x, z);
        if (regions.ready(world.dimension(), grid, x, z)) {
            Long previous = lastTrace.put(world.dimension(), key);
            if (previous == null || previous != key) exploration.trace(grid, world.dimension(), previous == null ? key : previous, key, settings.tuning(),
                System.currentTimeMillis());
        }
    }

    public void submitIfDue(long tick) {
        if (regions.memory() != null && analysis == null && !windows.isEmpty() && tick - lastAnalysis >= settings.integer("analysis-ticks")) {
            lastAnalysis = tick;
            submitAnalysis();
        }
    }

    public void dirty(int x, int z) {
        Window window = new Window(world.server(), world.dimension(), world.session(), Math.floorDiv(x, 32) * 32 + 16, Math.floorDiv(z, 32) * 32 + 16);
        if (queued.size() < 64 && queued.add(window)) windows.addLast(window);
    }

    public void prioritize(long tip) {
        int x = Math.floorDiv(HunterCell.x(tip), 32) * 32 + 16;
        int z = Math.floorDiv(HunterCell.z(tip), 32) * 32 + 16;
        Window window = new Window(world.server(), world.dimension(), world.session(), x, z);
        if (window.equals(analyzing)) return;
        windows.remove(window);
        if (queued.add(window) && queued.size() > 64) queued.remove(windows.removeLast());
        windows.addFirst(window);
    }

    private void submitAnalysis() {
        analyzing = windows.removeFirst();
        queued.remove(analyzing);
        Window window = analyzing;
        if (window.session() != world.session()) { analyzing = null; return; }
        HunterGrid grid = regions.memory().server(window.server()).get(window.dimension());
        HunterTuning tuning = settings.tuning();
        Map<Long, HunterCell> cells = grid.cells(window.x(), window.z(), tuning.radius());
        int vd = grid.measuredVd();
        long now = System.currentTimeMillis();
        analysisStartedAt = now;
        List<HunterSignal> signals = grid.signals(window.x() * 16.0, window.z() * 16.0, tuning.radius() * 16, now, settings.signalPolicy());
        List<HunterCell> trail = cells.values().stream().filter(cell -> cell.era().trail()).toList();
        windowReading = new HunterActivityWatch.Reading(trail.size(), false, cells.size() >= (2 * tuning.radius() + 1) * (2 * tuning.radius() + 1),
            (int) trail.stream().map(HunterCell::era).distinct().count());
        analysis = analyzer.submit(() -> {
            clusters.log(window.dimension(), window.x(), window.z(), signals, log);
            return new HunterTopology().analyze(window.dimension(), cells, window.x(), window.z(), vd, tuning, now);
        });
    }

    private void finishAnalysis() {
        if (analysis == null || !analysis.isDone()) return;
        try {
            HunterTopologyResult result = analysis.get();
            if (analyzing.session() != world.session() || regions.memory() == null) return;
            HunterGrid grid = regions.memory().server(analyzing.server()).get(result.dimension());
            Set<String> known = grid.trailMap().branches().stream().map(HunterTrailMap.Branch::id).collect(Collectors.toSet());
            exploration.merge(grid, ownPassages.exclude(result, regions.memory().server(analyzing.server())), settings.tuning(),
                settings.integer("metadata-per-region"), System.currentTimeMillis(), log);
            long mergedAt = System.currentTimeMillis();
            if (HunterDiagnostics.on()) {
                long created = grid.trailMap().branches().stream().filter(branch -> !known.contains(branch.id())).count();
                log.accept("HunterBot WINDOW_DONE x=" + result.centerX() + " z=" + result.centerZ() + " radius=" + result.radius()
                    + " segments=" + result.segments().size() + " branchesCreated=" + created
                    + " nodes=" + nodeCounts(result) + " dense=" + result.dense() + " analysisMs=" + (mergedAt - analysisStartedAt)
                    + (result.noSegment().isEmpty() ? "" : " noSegment=" + result.noSegment()) + result.trace());
            }
            if (windowReading != null) activity.note(result.dimension(), result.centerX(), result.centerZ(), new HunterActivityWatch.Reading(windowReading.activity(),
                result.nodes().stream().anyMatch(node -> node.kind() == HunterNode.Kind.END), windowReading.complete(), windowReading.eras()), settings.decimal("motif-concentration-factor"));
            int previous = grid.measuredVd();
            exploration.measureVd(grid, settings.integer("min-width-samples"));
            if (grid.measuredVd() != previous) log.accept("HunterBot MEASURED_VD dim=" + result.dimension() + " vd=" + grid.measuredVd()
                + " width=" + (2 * grid.measuredVd() + 1) + " samples=" + grid.measuredWidthSamples() + " expected112Width=9 measurementOnly=true");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.accept("HunterBot WINDOW_DROPPED interrupted " + analyzing);
        } catch (ExecutionException | RuntimeException ex) { log.accept("HunterBot WINDOW_DROPPED " + analyzing + " reason=" + ex.getMessage()); }
        finally { analysis = null; analyzing = null; }
    }

    private static String nodeCounts(HunterTopologyResult result) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String kind : List.of("STOP", "HUB", "FORK", "CROSSING", "END")) counts.put(kind, 0);
        for (HunterNode node : result.nodes()) {
            String kind = node.kind() == HunterNode.Kind.SQUARE ? "SQUARE" + node.side() : node.kind().name();
            counts.merge(kind, 1, Integer::sum);
        }
        return counts.entrySet().stream().map(entry -> entry.getKey() + "=" + entry.getValue()).collect(Collectors.joining(","));
    }

    public void finish() { finishAnalysis(); }

    @Override
    public void close() {
        if (analysis != null) analysis.cancel(true);
        analyzer.shutdownNow();
    }

    private record Window(String server, HunterDimension dimension, int session, int x, int z) {}
}
