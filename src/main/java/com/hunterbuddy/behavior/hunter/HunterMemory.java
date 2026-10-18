package com.hunterbuddy.behavior.hunter;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

public final class HunterMemory {
    public int version = 2;
    public final Map<String, Map<HunterDimension, Summary>> summaries = new HashMap<>();
    private final transient Map<String, Map<HunterDimension, HunterGrid>> servers = new HashMap<>();

    public Map<HunterDimension, HunterGrid> server(String server) {
        Map<HunterDimension, HunterGrid> grids = servers.computeIfAbsent(server, ignored -> new EnumMap<>(HunterDimension.class));
        for (HunterDimension dimension : HunterDimension.values()) grids.computeIfAbsent(dimension, ignored -> {
            HunterGrid grid = new HunterGrid();
            Summary summary = summaries.getOrDefault(server, Map.of()).get(dimension);
            if (summary != null) {
                grid.measuredVd = summary.measuredVd();
                grid.squareCounts.putAll(summary.squareCounts());
                grid.measurements.restore(summary.measurements());
                grid.signalCounts.restore(summary.signals());
                if (summary.checks() != null) grid.checkStats = summary.checks().snapshot();
            }
            return grid;
        });
        return grids;
    }

    public HunterMemory snapshot() {
        HunterMemory copy = new HunterMemory();
        summaries.forEach((server, dimensions) -> {
            Map<HunterDimension, Summary> values = new EnumMap<>(HunterDimension.class);
            values.putAll(dimensions);
            copy.summaries.put(server, values);
        });
        servers.forEach((server, dimensions) -> {
            Map<HunterDimension, Summary> values = copy.summaries.computeIfAbsent(server, ignored -> new EnumMap<>(HunterDimension.class));
            dimensions.forEach((dimension, grid) -> values.put(dimension, new Summary(grid.measuredVd,
                Map.copyOf(grid.squareCounts), grid.measurements.snapshot(), grid.signalCounts.snapshot(), grid.checkStats.snapshot())));
        });
        return copy;
    }

    public void retire(String server) {
        Map<HunterDimension, HunterGrid> grids = servers.remove(server);
        if (grids == null) return;
        Map<HunterDimension, Summary> values = new EnumMap<>(HunterDimension.class);
        grids.forEach((dimension, grid) -> values.put(dimension, new Summary(grid.measuredVd,
            Map.copyOf(grid.squareCounts), grid.measurements.snapshot(), grid.signalCounts.snapshot(), grid.checkStats.snapshot())));
        summaries.put(server, values);
    }

    public record Summary(int measuredVd, Map<Integer, Long> squareCounts, Map<ChunkEra, HunterMeasurements.Totals> measurements,
                          Map<HunterSignal.Kind, Map<ChunkEra, Long>> signals, HunterCheckStats checks) {
    }
}
