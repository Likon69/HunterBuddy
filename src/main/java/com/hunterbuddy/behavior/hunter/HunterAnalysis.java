package com.hunterbuddy.behavior.hunter;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;

public final class HunterAnalysis implements AutoCloseable {
    private final HunterSettings settings;
    private final Consumer<String> log;
    private final HunterWorldSession world;
    private final HunterRegionMemory regions;
    private final HunterExploration exploration = new HunterExploration();
    private final HunterOwnPassages ownPassages = new HunterOwnPassages();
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

    public HunterAnalysis(HunterSettings settings, Consumer<String> log, HunterWorldSession world, HunterRegionMemory regions) {
        this.settings = settings;
        this.log = log;
        this.world = world;
        this.regions = regions;
    }

    public void clearTrace() { lastTrace.clear(); }
    public void clearWindows() { windows.clear(); queued.clear(); }

    public void trace(int x, int z) {
        HunterGrid grid = regions.grid();
        long key = HunterCell.key(x, z);
        if (regions.ready(world.dimension(), grid, x, z)) {
            Long previous = lastTrace.put(world.dimension(), key);
            if (previous == null || previous != key) exploration.trace(grid, world.dimension(), previous == null ? key : previous, key, settings.tuning(), System.currentTimeMillis());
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

    private void submitAnalysis() {
        analyzing = windows.removeFirst();
        queued.remove(analyzing);
        Window window = analyzing;
        if (window.session() != world.session()) { analyzing = null; return; }
        HunterGrid grid = regions.memory().server(window.server()).get(window.dimension());
        HunterTuning tuning = settings.tuning();
        Map<Long, HunterCell> cells = grid.cells(window.x(), window.z(), tuning.radius());
        int vd = grid.measuredVd;
        long now = System.currentTimeMillis();
        analysis = analyzer.submit(() -> new HunterTopology().analyze(window.dimension(), cells, window.x(), window.z(), vd, tuning, now));
    }

    private void finishAnalysis() {
        if (analysis == null || !analysis.isDone()) return;
        try {
            HunterTopologyResult result = analysis.get();
            if (analyzing.session() != world.session() || regions.memory() == null) return;
            HunterGrid grid = regions.memory().server(analyzing.server()).get(result.dimension());
            HunterTopologyResult applied = ownPassages.exclude(result, regions.memory().server(analyzing.server()));
            exploration.merge(grid, applied, settings.tuning(),
                settings.integer("metadata-per-region"), System.currentTimeMillis(), log);
            if (HunterPerceptionLog.enabled()) HunterPerceptionLog.async(result.dimension(), "ANALYSIS",
                HunterPerceptionLog.data("centerX", result.centerX(), "centerZ", result.centerZ(), "radius", result.radius(),
                    "segments", applied.segments(), "nodes", applied.nodes().stream().map(HunterNode::snapshot).toList(),
                    "completeWidths", new java.util.LinkedHashMap<>(applied.completeWidths())));
            int previous = grid.measuredVd;
            exploration.measureVd(grid, settings.integer("min-width-samples"));
            HunterPerceptionLog.async(result.dimension(), "MEASURED_VD", HunterPerceptionLog.data("value", grid.measuredVd, "samples", grid.measuredWidthSamples));
            if (HunterPerceptionLog.enabled()) HunterPerceptionLog.async(result.dimension(), "GRID_TOPOLOGY", HunterPerceptionLog.topology(grid));
            if (grid.measuredVd != previous) log.accept("HunterBot MEASURED_VD dim=" + result.dimension() + " vd=" + grid.measuredVd
                + " width=" + (2 * grid.measuredVd + 1) + " samples=" + grid.measuredWidthSamples + " expected112Width=9 measurementOnly=true");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.accept("HunterBot WINDOW_DROPPED interrupted " + analyzing);
        } catch (ExecutionException | RuntimeException ex) { log.accept("HunterBot WINDOW_DROPPED " + analyzing + " reason=" + ex.getMessage()); }
        finally { analysis = null; analyzing = null; }
    }

    public void finish() { finishAnalysis(); }

    @Override
    public void close() {
        if (analysis != null) analysis.cancel(true);
        analyzer.shutdownNow();
    }

    private record Window(String server, HunterDimension dimension, int session, int x, int z) {}
}
