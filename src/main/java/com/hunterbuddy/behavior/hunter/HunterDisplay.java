package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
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
    private final HunterAnalysis analysis;
    private final HunterEvaluation evaluation;
    private final HunterHud hud;
    private final HunterWaypoints waypoints;
    private final HunterInfo info;
    private HunterRoute route;
    private List<String> pilotLines = List.of();
    private List<String> checkLines = List.of();
    private boolean waypointEnabled;
    private long lastMetrics;
    private long lastInfo;

    public HunterDisplay(HunterSettings settings, Consumer<String> log, HunterWorldSession world, HunterRegionMemory regions,
                         HunterChunkIntake chunks, HunterSignalIntake signals, HunterAnalysis analysis, HunterEvaluation evaluation) {
        this.settings = settings;
        this.log = log;
        this.world = world;
        this.regions = regions;
        this.chunks = chunks;
        this.signals = signals;
        this.analysis = analysis;
        this.evaluation = evaluation;
        hud = new HunterHud(settings, this::hudLines);
        waypoints = new HunterWaypoints(log);
        info = new HunterInfo(settings, world, regions, evaluation);
    }

    public HunterHud hud() { return hud; }
    public void route(HunterRoute route) { this.route = route; }
    public void checkLines(List<String> lines) { checkLines = List.copyOf(lines); }
    public void pilotLines(List<String> lines) { pilotLines = List.copyOf(lines); }
    public void pin(String name, HunterDimension dim, int x, int z) { waypoints.pin(name, dim, x, z); }
    public void hit(String id, HunterCheckPoint point) { waypoints.hit(id, point); }
    public void seen(String id, HunterCheckPoint point) { waypoints.seen(id, point); }

    public void syncWaypoints() {
        if (settings.waypoints()) {
            if (!waypointEnabled) regions.memory().server(world.server()).values().forEach(grid -> grid.nodes.values().stream()
                .filter(node -> node.kind == HunterNode.Kind.SQUARE || node.kind == HunterNode.Kind.END || node.kind == HunterNode.Kind.STOP)
                .forEach(node -> grid.waypointChanges.add(node.id)));
            waypoints.sync(world.dimension(), regions.grid());
        } else regions.memory().server(world.server()).values().forEach(grid -> { grid.waypointChanges.clear(); grid.waypointRemoved.clear(); });
        waypointEnabled = settings.waypoints();
    }

    public void metricsIfDue(long tick) {
        if (tick - lastMetrics >= 200) {
            lastMetrics = tick;
            log.accept("HunterBot TIMING dim=" + world.dimension() + " " + regions.grid().measurements.timing() + " dropped=" + (chunks.dropped() + signals.dropped()));
            for (ChunkEra era : ChunkEra.values()) log.accept("HunterBot SHADOW_ERA dim=" + world.dimension() + " " + regions.grid().measurements.era(era));
            log.accept("HunterBot SIGNAL_TOTALS dim=" + world.dimension() + " counts=" + regions.grid().signalCounts.snapshot()
                + " dropped=" + signals.captureDropped());
            evaluation.radiusEstimates().forEach(estimate -> log.accept("HunterBot " + estimate.describe(world.dimension())));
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

    public List<String> hudLines() {
        List<String> lines = new ArrayList<>();
        lines.add("HunterBot " + (settings.autopilot() ? "PILOT" : "SHADOW") + " | " + (world.dimension() == null ? "waiting" : world.dimension()));
        HunterGrid grid = regions.grid();
        if (grid != null) {
            lines.add("vd=" + (grid.measuredVd == 0 ? "unmeasured" : grid.measuredVd) + " nodes=" + grid.nodes.size()
                + " segments=" + grid.segments.size() + " frontier=" + grid.frontier.size() + " regions=" + grid.regions.size());
            lines.add("M1 sides=" + grid.squareCounts);
            evaluation.radiusEstimates().forEach(estimate -> lines.add(estimate.describe(world.dimension())));
            lines.add("Signals=" + grid.signalCounts.totals());
            if (grid.lastSignal != null) lines.add("Last signal=" + grid.lastSignal.kind() + " @" + grid.lastSignal.x()
                + "," + grid.lastSignal.y() + "," + grid.lastSignal.z() + " era=" + grid.lastSignal.era());
            lines.add(grid.measurements.timing());
            if (world.dimension() == HunterDimension.NETHER) for (ChunkEra era : ChunkEra.values()) {
                if (era != ChunkEra.UNSEEN) lines.add(grid.measurements.era(era));
            }
        }
        lines.add("Received=" + chunks.observed() + " dropped=" + (chunks.dropped() + signals.dropped()) + " pending windows=" + analysis.pending());
        lines.addAll(pilotLines);
        lines.addAll(checkLines);
        if (checkLines.isEmpty()) lines.add("Portal check=" + (settings.portalCheck() ? "waiting for candidate" : "disabled"));
        HunterGrid checks = regions.grid(HunterDimension.NETHER);
        if (checks != null) lines.add("Checks=" + checks.checkStats.performed + " refused=" + checks.checkStats.refused
            + " last=" + checks.checkStats.lastResult + " meanSeconds=" + checks.checkStats.meanSeconds);
        lines.add(evaluation.latest());
        lines.addAll(evaluation.latestReasons().stream().limit(8).toList());
        if (evaluation.latestReasons().size() > 8) lines.add("Additional reasons=" + (evaluation.latestReasons().size() - 8));
        return List.copyOf(lines);
    }
}
