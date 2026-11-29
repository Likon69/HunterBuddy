package com.hunterbuddy.behavior.hunter.perception.found;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterHighways;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTuning;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntConsumer;
import java.util.function.Predicate;

public final class HunterFoundDetector {
    private final HunterHighways highways = new HunterHighways();

    public HunterFoundSite detect(HunterDimension dimension, HunterGrid grid, double x, double z, long now,
                                  HunterSegment trail, HunterSettings settings, Predicate<HunterSignal> ignored) {
        return detect(dimension, grid, x, z, now, trail, settings, ignored, chunks -> {});
    }

    public HunterFoundSite detect(HunterDimension dimension, HunterGrid grid, double x, double z, long now,
                                  HunterSegment trail, HunterSettings settings, Predicate<HunterSignal> ignored, IntConsumer constructionChunks) {
        HunterTuning tuning = settings.tuning();
        HunterFoundThresholds limits = HunterFoundThresholds.of(settings);
        List<HunterSignal> selected = new ArrayList<>();
        List<HunterSignal> construction = new ArrayList<>();
        Set<Long> chunks = new HashSet<>();
        for (HunterSignal signal : grid.signals(x, z, limits.radius(), now, settings.signalPolicy())) {
            if (ignored.test(signal) || highways.distance(dimension, signal.x(), signal.z()) <= tuning.highwayTolerance() || nearHub(grid, signal, tuning)) continue;
            switch (signal.kind()) {
                case SHULKER, CHEST, CONTAINER_OPEN, BED, TAMED, FRAME, ARMOR_STAND, SIGN, ROOF_BLOCK, ROOF_HOLE -> selected.add(signal);
                case PLAYER_BLOCK -> {
                    if (!inTrail(signal, trail)) {
                        construction.add(signal);
                        chunks.add(HunterCell.key(signal.chunkX(), signal.chunkZ()));
                    }
                }
                default -> {}
            }
        }
        constructionChunks.accept(chunks.size());
        if (chunks.size() >= limits.constructionChunks()) selected.addAll(construction);
        Map<HunterSignal.Kind, Long> counts = new EnumMap<>(HunterSignal.Kind.class);
        for (HunterSignal signal : selected) counts.merge(signal.kind(), signal.count(), Long::sum);
        HunterFoundCounts totals = HunterFoundCounts.of(counts);
        HunterFoundSite.Kind kind;
        if (totals.storage() >= limits.stashStorage() && totals.shulkers() >= limits.stashShulkers()) {
            kind = HunterFoundSite.Kind.STASH;
        } else if (totals.life() >= limits.baseLife() && totals.support() >= limits.baseSupport()) {
            kind = HunterFoundSite.Kind.BASE;
        } else return null;
        double total = selected.stream().mapToDouble(HunterSignal::count).sum();
        double centerX = selected.stream().mapToDouble(signal -> signal.x() * (double) signal.count()).sum() / total;
        double centerZ = selected.stream().mapToDouble(signal -> signal.z() * (double) signal.count()).sum() / total;
        return new HunterFoundSite(kind, dimension, centerX, centerZ, counts);
    }

    private boolean nearHub(HunterGrid grid, HunterSignal signal, HunterTuning tuning) {
        int radius = tuning.hubRadius();
        return grid.nodeIndex().query(signal.chunkX() - radius, signal.chunkZ() - radius, signal.chunkX() + radius, signal.chunkZ() + radius).stream()
            .anyMatch(node -> node.kind() == HunterNode.Kind.HUB && Math.hypot(node.x() - signal.x(), node.z() - signal.z()) <= radius * 16.0);
    }

    private boolean inTrail(HunterSignal signal, HunterSegment trail) {
        if (trail == null) return false;
        double x = signal.chunkX() + .5;
        double z = signal.chunkZ() + .5;
        List<Long> line = trail.centerline();
        for (int index = 0; index < line.size(); index++) {
            long start = line.get(index);
            long end = line.get(Math.min(index + 1, line.size() - 1));
            double ax = HunterCell.x(start) + .5;
            double az = HunterCell.z(start) + .5;
            double dx = HunterCell.x(end) - HunterCell.x(start);
            double dz = HunterCell.z(end) - HunterCell.z(start);
            double length = dx * dx + dz * dz;
            double fraction = length == 0 ? 0 : Math.clamp(((x - ax) * dx + (z - az) * dz) / length, 0, 1);
            if (Math.hypot(x - ax - fraction * dx, z - az - fraction * dz) <= trail.width()) return true;
        }
        return false;
    }
}
