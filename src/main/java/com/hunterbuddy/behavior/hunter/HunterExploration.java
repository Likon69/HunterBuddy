package com.hunterbuddy.behavior.hunter;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class HunterExploration {
    public void merge(HunterGrid grid, HunterTopologyResult result, HunterTuning tuning, long now) {
        int interior = result.radius() - 18;
        Set<String> updated = new HashSet<>();
        for (HunterNode node : result.nodes()) {
            HunterNode old = grid.nodes.values().stream().filter(candidate -> candidate.kind == node.kind && candidate.square == node.square && candidate.era == node.era
                && candidate.side == node.side && Math.max(Math.abs(candidate.chunkX - node.chunkX), Math.abs(candidate.chunkZ - node.chunkZ)) <= 2)
                .min(Comparator.comparingDouble(candidate -> Math.hypot(candidate.chunkX - node.chunkX, candidate.chunkZ - node.chunkZ))).orElse(null);
            if (old == null) {
                grid.nodes.put(node.id, node);
                updated.add(node.id);
            } else {
                old.seenAt = node.seenAt;
                old.segments = node.segments;
                updated.add(old.id);
            }
        }
        grid.nodes.values().removeIf(node -> Math.abs(node.chunkX - result.centerX()) < interior
            && Math.abs(node.chunkZ - result.centerZ()) < interior && !updated.contains(node.id));
        Set<String> segmentIds = new HashSet<>();
        for (HunterSegment segment : result.segments()) {
            grid.segments.put(segment.id(), segment);
            segmentIds.add(segment.id());
        }
        grid.segments.values().removeIf(segment -> !segmentIds.contains(segment.id()) && segment.centerline().stream().allMatch(key ->
            Math.abs(HunterCell.x(key) - result.centerX()) < interior && Math.abs(HunterCell.z(key) - result.centerZ()) < interior));
        grid.widthSamples.putAll(result.completeWidths());
        grid.portals.values().removeIf(portal -> portal.source() == HunterPortal.Source.INFERRED && !grid.nodes.containsKey(portal.id()));
        for (HunterNode node : grid.nodes.values()) {
            if (node.square == HunterNode.Square.SQUARE_PORTAL_112 || node.square == HunterNode.Square.SQUARE_PORTAL_MODERN) {
                grid.portals.put(node.id, new HunterPortal(node.id, node.x(), 0, node.z(), HunterPortal.Source.INFERRED, node.seenAt));
            }
        }
        refreshFrontier(grid, tuning, now);
    }

    public int measureVd(HunterGrid grid, int minSamples) {
        Map<Integer, Integer> counts = new HashMap<>();
        grid.widthSamples.values().forEach(width -> counts.merge(width, 1, Integer::sum));
        Map.Entry<Integer, Integer> mode = counts.entrySet().stream()
            .max(Map.Entry.<Integer, Integer>comparingByValue().thenComparing(Map.Entry.comparingByKey())).orElse(null);
        if (mode != null && mode.getValue() >= minSamples) grid.measuredVd = (mode.getKey() - 1) / 2;
        return grid.measuredVd;
    }

    public void trace(HunterGrid grid, long previous, long current) {
        if (Math.max(Math.abs(HunterCell.x(current) - HunterCell.x(previous)), Math.abs(HunterCell.z(current) - HunterCell.z(previous))) > 8) {
            grid.playerTrace.add(current);
            return;
        }
        grid.playerTrace.addAll(HunterTopology.interpolate(previous, current));
    }

    public void refreshFrontier(HunterGrid grid, HunterTuning tuning, long now) {
        Map<String, HunterFrontier> previous = new HashMap<>(grid.frontier);
        grid.frontier.clear();
        for (HunterSegment segment : grid.segments.values()) {
            if (segment.centerline().stream().allMatch(key -> visited(grid, key))) grid.traversed.add(segment.id());
            if (grid.traversed.contains(segment.id())) continue;
            addFrontier(grid, segment, false, previous, tuning, now);
            addFrontier(grid, segment, true, previous, tuning, now);
        }
    }

    private void addFrontier(HunterGrid grid, HunterSegment segment, boolean reverse, Map<String, HunterFrontier> previous,
                              HunterTuning tuning, long now) {
        List<Long> line = reverse ? segment.centerline().reversed() : segment.centerline();
        if (line.stream().limit(5).allMatch(key -> visited(grid, key))) return;
        long target = line.getFirst();
        long next = line.get(Math.min(5, line.size() - 1));
        double heading = Math.atan2(HunterCell.z(next) - HunterCell.z(target), HunterCell.x(next) - HunterCell.x(target));
        HunterNode node = grid.nodes.values().stream().filter(candidate -> candidate.segments.contains(segment.id()))
            .filter(candidate -> Math.hypot(candidate.chunkX - HunterCell.x(target), candidate.chunkZ - HunterCell.z(target)) <= 3)
            .min(Comparator.comparingDouble(candidate -> Math.hypot(candidate.chunkX - HunterCell.x(target), candidate.chunkZ - HunterCell.z(target)))).orElse(null);
        long hubs = grid.nodes.values().stream().filter(candidate -> candidate.kind == HunterNode.Kind.HUB
            && Math.hypot(candidate.chunkX - HunterCell.x(target), candidate.chunkZ - HunterCell.z(target)) <= tuning.hubRadius()).count();
        long similar = grid.segments.values().stream().filter(branch -> !branch.id().equals(segment.id())
            && Math.abs(Math.IEEEremainder(branch.heading() - heading, Math.PI)) < Math.toRadians(tuning.crossingAngle())
            && branch.centerline().stream().anyMatch(key -> Math.hypot(HunterCell.x(key) - HunterCell.x(target),
                HunterCell.z(key) - HunterCell.z(target)) <= tuning.hubRadius())).count();
        double freshness = 1.0 / (1 + Math.max(0, now - segment.observedAt()) / (double) tuning.freshMaxAgeMs());
        double priority = Math.max(1, node == null ? 1 : node.score) * freshness
            / (1 + hubs) / (1 + similar) / Math.max(1, segment.width()) / (1 + segment.maxGap());
        String id = segment.id() + (reverse ? ":B" : ":A");
        grid.frontier.put(id, new HunterFrontier(id, node == null ? "" : node.id, segment.id(), target,
            heading, priority, previous.containsKey(id) ? previous.get(id).discoveredAt() : segment.observedAt()));
    }

    private boolean visited(HunterGrid grid, long key) {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            if (grid.playerTrace.contains(HunterCell.key(HunterCell.x(key) + x, HunterCell.z(key) + z))) return true;
        }
        return false;
    }
}
