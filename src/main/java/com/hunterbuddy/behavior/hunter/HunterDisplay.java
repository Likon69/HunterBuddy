package com.hunterbuddy.behavior.hunter;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.MinecraftClient;

public final class HunterDisplay {
    private static final long INFO_TICKS = 10;
    private final HunterSettings settings;
    private final Consumer<String> log;
    private final HunterWorldSession world;
    private final HunterRegionMemory regions;
    private final HunterChunkIntake chunks;
    private final HunterSignalIntake signals;
    private final HunterEvaluation evaluation;
    private final HunterWaypoints waypoints;
    private final HunterInfo info;
    private HunterRoute route;
    private List<String> checkLines = List.of();
    private boolean waypointEnabled;
    private long lastMetrics;
    private long lastCensus;
    private long lastInfo;

    public HunterDisplay(HunterSettings settings, Consumer<String> log, HunterWorldSession world, HunterRegionMemory regions,
                         HunterChunkIntake chunks, HunterSignalIntake signals, HunterEvaluation evaluation) {
        this.settings = settings;
        this.log = log;
        this.world = world;
        this.regions = regions;
        HunterMapPanel.bind(settings, () -> world.dimension() == null ? null : HunterAtlasMaps.atlas(world.server(), world.dimension()), nanos -> {
            HunterGrid grid = regions.grid();
            if (grid != null) grid.measurements.panel(nanos);
        });
        this.chunks = chunks;
        this.signals = signals;
        this.evaluation = evaluation;
        waypoints = new HunterWaypoints(log);
        info = new HunterInfo(settings, world, regions, evaluation);
    }

    public void route(HunterRoute route) {
        this.route = route;
        HunterJournal.get().activity(HunterActivity.WAITING);
        evaluation.route(route);
        chunks.userPortals(route == null ? null : route.userPortals);
    }
    public void checkLines(List<String> lines) { checkLines = List.copyOf(lines); }
    public void pin(String name, HunterDimension dim, int x, int z) { waypoints.pin(name, dim, x, z); }

    public void syncWaypoints() {
        if (settings.waypoints()) {
            if (!waypointEnabled) regions.memory().server(world.server()).values().forEach(grid -> grid.nodes.values().stream()
                .filter(node -> node.kind == HunterNode.Kind.SQUARE || node.kind == HunterNode.Kind.END || node.kind == HunterNode.Kind.STOP)
                .forEach(node -> grid.waypointChanges.add(node.id)));
            waypoints.sync(world.dimension(), regions.grid());
        } else regions.memory().server(world.server()).values().forEach(grid -> { grid.waypointChanges.clear(); grid.waypointRemoved.clear(); });
        waypointEnabled = settings.waypoints();
    }

    void atlas(long tick) {
        long started = System.nanoTime();
        try {
            HunterAtlasMaps.observe(world, regions, route, tick);
            HunterAtlasStatus.publishAll(world, regions, route, tick);
            HunterAtlasMaps.refresh(world.server());
        } finally {
            regions.grid().measurements.atlas(System.nanoTime() - started);
        }
    }

    public void metricsIfDue(long tick) {
        censusIfDue(tick);
        if (tick - lastMetrics >= 200) {
            lastMetrics = tick;
            log.accept("HunterBot TIMING dim=" + world.dimension() + " " + regions.grid().measurements.timing() + " dropped=" + (chunks.dropped() + signals.dropped()));
            for (ChunkEra era : ChunkEra.values()) log.accept("HunterBot SHADOW_ERA dim=" + world.dimension() + " " + regions.grid().measurements.era(era));
            log.accept("HunterBot SIGNAL_TOTALS dim=" + world.dimension() + " counts=" + regions.grid().signalCounts.snapshot()
                + " dropped=" + signals.captureDropped());
            evaluation.radiusEstimates().forEach(estimate -> log.accept("HunterBot " + estimate.describe(world.dimension())));
        }
    }

    private void censusIfDue(long tick) {
        if (tick - lastCensus < settings.integer("census-log-seconds") * 20L) return;
        lastCensus = tick;
        HunterTrailCensus census = regions.grid().census;
        for (HunterSignal.Kind kind : HunterSignal.Kind.values()) {
            if (census.carrying(kind) > 0) log.accept("HunterBot TRAIL_CENSUS dim=" + world.dimension() + " " + census.describe(kind));
        }
    }

    public void infoIfDue(long tick) {
        if (tick >= lastInfo && tick - lastInfo < INFO_TICKS) return;
        lastInfo = tick;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) return;
        try {
            HunterJournal.get().info(info.build(route, checkLines, tick));
        } catch (RuntimeException ex) {
            HunterJournal.get().info(List.of(new HunterInfoRow("Info", "unavailable: " + ex, HunterInfoRow.Level.BAD)));
        }
    }
}
