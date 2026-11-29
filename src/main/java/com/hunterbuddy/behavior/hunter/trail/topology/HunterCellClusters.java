package com.hunterbuddy.behavior.hunter.trail.topology;

import com.hunterbuddy.behavior.hunter.journal.trace.HunterDiagnostics;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterHighways;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public final class HunterCellClusters {
    private static final int MAX_LOGGED = 20;
    private static final int BLOCKS_PER_CHUNK = 16;
    private static final Set<HunterSignal.Kind> WATCHED = Set.of(HunterSignal.Kind.ROOF_BLOCK, HunterSignal.Kind.FIRE, HunterSignal.Kind.ITEM);

    private record Cluster(List<Long> cells, Map<HunterSignal.Kind, Integer> signals) {}

    private final HunterHighways highways = new HunterHighways();

    public void log(HunterDimension dimension, int centerX, int centerZ, List<HunterSignal> signals, Consumer<String> log) {
        if (!HunterDiagnostics.on()) return;
        long started = System.nanoTime();
        Map<Long, Map<HunterSignal.Kind, Integer>> perCell = new HashMap<>();
        for (HunterSignal signal : signals) {
            if (!WATCHED.contains(signal.kind())) continue;
            long key = HunterCell.key(signal.chunkX(), signal.chunkZ());
            perCell.computeIfAbsent(key, ignored -> new EnumMap<>(HunterSignal.Kind.class)).merge(signal.kind(), (int) signal.count(), Integer::sum);
        }
        List<Cluster> clusters = clusters(perCell);
        clusters.sort(Comparator.comparingInt((Cluster cluster) -> cluster.cells().size()).reversed());
        for (Cluster cluster : clusters.subList(0, Math.min(MAX_LOGGED, clusters.size()))) log.accept(describe(dimension, centerX, centerZ, cluster));
        log.accept("HunterBot CELL_CLUSTERS window=" + centerX + "," + centerZ + " signalCells=" + perCell.size() + " clusters=" + clusters.size()
            + " logged=" + Math.min(MAX_LOGGED, clusters.size()) + " ms=" + String.format(java.util.Locale.ROOT, "%.2f", (System.nanoTime() - started) / 1e6));
    }

    private static List<Cluster> clusters(Map<Long, Map<HunterSignal.Kind, Integer>> perCell) {
        List<Cluster> clusters = new ArrayList<>();
        Set<Long> visited = new HashSet<>();
        for (long start : perCell.keySet()) {
            if (!visited.add(start)) continue;
            List<Long> cells = new ArrayList<>();
            Map<HunterSignal.Kind, Integer> signals = new EnumMap<>(HunterSignal.Kind.class);
            Deque<Long> queue = new ArrayDeque<>(List.of(start));
            while (!queue.isEmpty()) {
                long cell = queue.poll();
                cells.add(cell);
                perCell.get(cell).forEach((kind, count) -> signals.merge(kind, count, Integer::sum));
                for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                    long next = HunterCell.key(HunterCell.x(cell) + dx, HunterCell.z(cell) + dz);
                    if (perCell.containsKey(next) && visited.add(next)) queue.add(next);
                }
            }
            clusters.add(new Cluster(cells, signals));
        }
        return clusters;
    }

    private String describe(HunterDimension dimension, int centerX, int centerZ, Cluster cluster) {
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
        for (long cell : cluster.cells()) {
            minX = Math.min(minX, HunterCell.x(cell));
            maxX = Math.max(maxX, HunterCell.x(cell));
            minZ = Math.min(minZ, HunterCell.z(cell));
            maxZ = Math.max(maxZ, HunterCell.z(cell));
        }
        int width = Math.min(maxX - minX, maxZ - minZ) + 1, span = Math.max(maxX - minX, maxZ - minZ) + 1;
        double blockX = (minX + maxX + 1) / 2.0 * BLOCKS_PER_CHUNK, blockZ = (minZ + maxZ + 1) / 2.0 * BLOCKS_PER_CHUNK;
        return "HunterBot CELL_CLUSTER window=" + centerX + "," + centerZ + " cells=" + cluster.cells().size() + " width=" + width + " span=" + span
            + " roof=" + cluster.signals().getOrDefault(HunterSignal.Kind.ROOF_BLOCK, 0) + " fire=" + cluster.signals().getOrDefault(HunterSignal.Kind.FIRE, 0)
            + " item=" + cluster.signals().getOrDefault(HunterSignal.Kind.ITEM, 0) + " centre=" + Math.round(blockX / BLOCKS_PER_CHUNK) + ","
            + Math.round(blockZ / BLOCKS_PER_CHUNK) + " highwayBlocks=" + Math.round(highways.distance(dimension, blockX, blockZ));
    }
}
