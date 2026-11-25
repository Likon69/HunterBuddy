package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.journal.activity.HunterJournal;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortal;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterTopology;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterTopologyResult;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public final class HunterExploration {
    private record NodeObservation(HunterTopologyResult topology, Map<String, String> aliases) {}
    private final HunterHighways highways = new HunterHighways();

    public void merge(HunterGrid grid, HunterTopologyResult result, HunterTuning tuning, int budget, long now, Consumer<String> log) {
        grid.trailMap().residentRegions(grid.regions().keySet());
        Map<String, String> aliases = grid.trailMap().consolidate(result, log);
        grid.measurements().keepBits(grid.trailMap().keepBitsNanos());
        int interior = result.radius() - 18;
        Set<String> updated = new HashSet<>();
        Map<String, HunterSegment> incoming = mergeSegments(grid, result, aliases);
        mergeNodes(grid, new NodeObservation(result, aliases), tuning, new NodeUpdates(updated, log));
        removeMissingNodes(grid, result, interior, updated);
        removeMissingSegments(grid, result, interior, incoming);
        recordWidths(grid, result);
        for (HunterSegment segment : incoming.values()) refresh(grid, result.dimension(), segment, tuning, now);
        bound(grid, budget);
    }

    private record NodeUpdates(Set<String> updated, Consumer<String> log) {}

    private Map<String, HunterSegment> mergeSegments(HunterGrid grid, HunterTopologyResult result, Map<String, String> aliases) {
        Map<String, HunterSegment> incoming = new HashMap<>();
        for (HunterSegment observed : result.segments()) {
            String identity = aliases.get(observed.id());
            if (identity == null) continue;
            HunterSegment segment = identified(observed, identity);
            long anchor = segment.centerline().get(segment.centerline().size() / 2);
            if (!grid.regions().containsKey(HunterRegion.key(HunterCell.x(anchor), HunterCell.z(anchor)))) continue;
            grid.putSegment(segment);
            incoming.put(segment.id(), segment);
        }
        return incoming;
    }

    private void mergeNodes(HunterGrid grid, NodeObservation observation, HunterTuning tuning, NodeUpdates changes) {
        for (HunterNode node : observation.topology().nodes()) {
            node.remapSegments(observation.aliases());
            if (!grid.regions().containsKey(HunterRegion.key(node.chunkX(), node.chunkZ()))) continue;
            var incident = node.segments().stream().map(grid.segments()::get).filter(segment -> segment != null).toList();
            if (node.kind() != HunterNode.Kind.SQUARE && !incident.isEmpty()
                && incident.stream().allMatch(segment -> highways.follows(observation.topology().dimension(), segment, tuning))) continue;
            int reach = Math.max(18, node.side());
            HunterNode old = grid.nodeIndex().query(node.chunkX() - reach, node.chunkZ() - reach, node.chunkX() + reach, node.chunkZ() + reach).stream()
                .filter(candidate -> candidate.kind() == node.kind() && candidate.square() == node.square() && candidate.era() == node.era())
                .filter(candidate -> node.kind() == HunterNode.Kind.SQUARE ? overlaps(candidate, node)
                    : !java.util.Collections.disjoint(candidate.segments(), node.segments())
                        && Math.max(Math.abs(candidate.chunkX() - node.chunkX()), Math.abs(candidate.chunkZ() - node.chunkZ())) <= 2)
                .max(Comparator.comparingInt(candidate -> candidate.side())).orElse(null);
            if (node.kind() == HunterNode.Kind.SQUARE && !ringResident(grid, node)) {
                if (old != null) changes.updated().add(old.id());
                continue;
            }
            if (old != null && old.kind() == HunterNode.Kind.SQUARE && old.side() > node.side()) { changes.updated().add(old.id()); continue; }
            if (old != null && old.side() != node.side()) {
                if (old.measured()) grid.forgetSquareMeasurement(old.side());
                grid.removeNode(old.id(), true);
                grid.removePortal(old.id());
                old = null;
            }
            old = observeNode(grid, node, old, changes.log());
            changes.updated().add(old.id());
            if (old.kind() == HunterNode.Kind.SQUARE && old.square() != HunterNode.Square.SQUARE_PASSAGE_MODERN) {
                grid.putPortal(new HunterPortal(old.id(), old.x(), 0, old.z(), HunterPortal.Source.INFERRED, old.seenAt()));
            }
        }
    }

    private HunterNode observeNode(HunterGrid grid, HunterNode node, HunterNode old, Consumer<String> log) {
            if (old == null) {
                grid.putNode(node);
                old = node;
                if (node.stopWidth() != null) log.accept("HunterBot " + node.stopWidth().describe() + " node=" + node.id());
                if (node.square() == HunterNode.Square.SQUARE_PASSAGE_MODERN) logPassage(node, log);
                else if (node.kind() == HunterNode.Kind.SQUARE) {
                    node.noteMeasured(true);
                    grid.noteSquareMeasurement(node.side());
                    log.accept("HunterBot M1_SQUARE dim=" + node.dimension() + " side=" + node.side() + " isolation=" + node.isolation()
                        + " knownPerimeter=" + node.knownPerimeter() + " count=" + grid.squareCounts().get(node.side()));
                    if (node.arrival() != null) logArrival(node, log);
                }
            } else {
                old.observeGeometry(node);
                if (node.arrival() != null && !node.arrival().equals(old.arrival())) {
                    old.noteArrival(node.arrival());
                    grid.requestWaypointUpdate(old.id());
                    logArrival(old, log);
                }
                grid.noteNodeChanged(old.id());
                grid.touch(old.chunkX(), old.chunkZ());
            }
        return old;
    }

    private void removeMissingNodes(HunterGrid grid, HunterTopologyResult result, int interior, Set<String> updated) {
        for (HunterNode node : grid.nodeIndex().query(result.centerX() - interior, result.centerZ() - interior,
            result.centerX() + interior, result.centerZ() + interior)) {
            int limit = result.radius() - Math.max(18, node.side() / 2 + 2);
            if (Math.abs(node.chunkX() - result.centerX()) < limit && Math.abs(node.chunkZ() - result.centerZ()) < limit
                && !updated.contains(node.id())) { grid.removeNode(node.id(), true); grid.removePortal(node.id()); }
        }
    }

    private void removeMissingSegments(HunterGrid grid, HunterTopologyResult result, int interior, Map<String, HunterSegment> incoming) {
        for (HunterSegment segment : grid.segmentIndex().query(result.centerX() - interior, result.centerZ() - interior,
            result.centerX() + interior, result.centerZ() + interior)) {
            if (!incoming.containsKey(segment.id()) && segment.centerline().stream().allMatch(key ->
                Math.abs(HunterCell.x(key) - result.centerX()) < interior && Math.abs(HunterCell.z(key) - result.centerZ()) < interior)) grid.removeSegment(segment.id());
        }
    }

    private void recordWidths(HunterGrid grid, HunterTopologyResult result) {
        result.completeWidths().forEach((key, width) -> {
            HunterRegion region = grid.regions().get(HunterRegion.key(HunterCell.x(key), HunterCell.z(key)));
            if (region != null) region.width(HunterCell.x(key), HunterCell.z(key), width);
        });
    }



    private HunterSegment identified(HunterSegment segment, String id) {
        return new HunterSegment(id, segment.centerline(), segment.era(), segment.heading(), segment.width(), segment.residual(),
            segment.gaps(), segment.gapMedian(), segment.maxGap(), segment.observedAt(), segment.virginFraction());
    }

    private void logArrival(HunterNode node, Consumer<String> log) {
        log.accept("HunterBot SQUARE_ARRIVAL_BUMP node=" + node.id() + " arrival=" + node.arrival().describe() + " estimate=true");
    }

    private void logPassage(HunterNode node, Consumer<String> log) {
        log.accept("HunterBot PASSAGE_SQUARE dim=" + node.dimension() + " side=" + node.side() + " center=" + (int) node.x() + "," + (int) node.z()
            + " estimate=true");
    }

    private static boolean ringResident(HunterGrid grid, HunterNode node) {
        int far = node.side();
        for (int dx : new int[] {-1, far}) for (int dz : new int[] {-1, far})
            if (!grid.regions().containsKey(HunterRegion.key(node.squareMinX() + dx, node.squareMinZ() + dz))) return false;
        return true;
    }

    private boolean overlaps(HunterNode a, HunterNode b) {
        int overlapX = Math.max(0, Math.min(a.squareMinX() + a.side(), b.squareMinX() + b.side()) - Math.max(a.squareMinX(), b.squareMinX()));
        int overlapZ = Math.max(0, Math.min(a.squareMinZ() + a.side(), b.squareMinZ() + b.side()) - Math.max(a.squareMinZ(), b.squareMinZ()));
        return overlapX * overlapZ * 2 > Math.min(a.side() * a.side(), b.side() * b.side());
    }

    private void bound(HunterGrid grid, int budget) {
        for (HunterRegion region : grid.regions().values()) {
            if (region.segments().size() > budget) {
                var oldest = region.segments().stream().map(grid.segments()::get).filter(segment -> segment != null)
                    .sorted(Comparator.comparingLong(HunterSegment::observedAt)).limit(region.segments().size() - budget).toList();
                oldest.forEach(segment -> grid.removeSegment(segment.id()));
            }
            if (region.nodes().size() > budget) {
                var oldest = region.nodes().stream().map(grid.nodes()::get).filter(node -> node != null)
                    .sorted(Comparator.comparingLong(node -> node.seenAt())).limit(region.nodes().size() - budget).toList();
                oldest.forEach(node -> { grid.removeNode(node.id(), true); grid.removePortal(node.id()); });
            }
        }
    }

    public int measureVd(HunterGrid grid, int minSamples) {
        Map<Integer, Integer> counts = new HashMap<>();
        for (HunterRegion region : grid.regions().values()) for (byte width : region.widthsSnapshot()) {
            if (width > 0) counts.merge(Byte.toUnsignedInt(width), 1, Integer::sum);
        }
        Map.Entry<Integer, Integer> mode = counts.entrySet().stream()
            .max(Map.Entry.<Integer, Integer>comparingByValue().thenComparing(Map.Entry.comparingByKey())).orElse(null);
        if (mode != null && mode.getValue() >= minSamples) {
            grid.recordViewMeasurement(mode);
        }
        return grid.measuredVd();
    }

    public void trace(HunterGrid grid, HunterDimension dimension, long previous, long current, HunterTuning tuning, long now) {
        boolean jump = Math.max(Math.abs(HunterCell.x(current) - HunterCell.x(previous)), Math.abs(HunterCell.z(current) - HunterCell.z(previous))) > 8;
        List<Long> path = jump ? List.of(current) : HunterTopology.interpolate(previous, current);
        grid.trailMap().residentRegions(grid.regions().keySet());
        if (jump) grid.trailMap().trace().end();
        grid.trailMap().trace().add(current);
        HunterJournal.get().tally().newTrail((int) path.stream().filter(key -> !grid.wasFlown(key)).count());
        path.forEach(grid::noteFlown);
        grid.saveMapChanges();
        for (long key : path) if (grid.regions().containsKey(HunterRegion.key(HunterCell.x(key), HunterCell.z(key)))) grid.visit(key);
        int x = HunterCell.x(current);
        int z = HunterCell.z(current);
        for (HunterSegment segment : grid.segmentIndex().query(x - 3, z - 3, x + 3, z + 3)) refresh(grid, dimension, segment, tuning, now);
    }

    public void refresh(HunterGrid grid, HunterDimension dimension, HunterSegment segment, HunterTuning tuning, long now) {
        grid.removeFrontier(segment.id() + ":A");
        grid.removeFrontier(segment.id() + ":B");
        if (!segment.era().trail() || highways.follows(dimension, segment, tuning)) return;
        if (segment.centerline().stream().allMatch(key -> visited(grid, key))) {
            grid.noteSegmentTraversed(segment.id());
            long anchor = segment.centerline().get(segment.centerline().size() / 2);
            grid.touch(HunterCell.x(anchor), HunterCell.z(anchor));
        }
        if (grid.traversed().contains(segment.id())) return;
        boolean departure = highways.touches(dimension, segment, tuning.highwayTolerance());
        double a = highways.distance(dimension, segment.centerline().getFirst());
        double b = highways.distance(dimension, segment.centerline().getLast());
        if (!departure || a >= b) addFrontier(grid, dimension, segment, false, tuning, now, departure);
        if (!departure || b > a) addFrontier(grid, dimension, segment, true, tuning, now, departure);
    }

    private void addFrontier(HunterGrid grid, HunterDimension dimension, HunterSegment segment, boolean reverse,
                             HunterTuning tuning, long now, boolean departure) {
        List<Long> line = reverse ? segment.centerline().reversed() : segment.centerline();
        if (line.stream().limit(5).allMatch(key -> visited(grid, key))) return;
        long target = line.getFirst();
        if (!grid.regions().containsKey(HunterRegion.key(HunterCell.x(target), HunterCell.z(target)))
            || highways.distance(dimension, target) <= tuning.highwayTolerance()) return;
        long next = line.get(Math.min(5, line.size() - 1));
        double heading = Math.atan2(HunterCell.z(target) - HunterCell.z(next), HunterCell.x(target) - HunterCell.x(next));
        int x = HunterCell.x(target);
        int z = HunterCell.z(target);
        HunterNode node = grid.nodeIndex().query(x - 3, z - 3, x + 3, z + 3).stream()
            .filter(candidate -> candidate.segments().contains(segment.id()) && Math.hypot(candidate.chunkX() - x, candidate.chunkZ() - z) <= 3)
            .min(Comparator.comparingDouble(candidate -> Math.hypot(candidate.chunkX() - x, candidate.chunkZ() - z))).orElse(null);
        long hubs = grid.nodeIndex().query(x - tuning.hubRadius(), z - tuning.hubRadius(), x + tuning.hubRadius(), z + tuning.hubRadius()).stream()
            .filter(candidate -> candidate.kind() == HunterNode.Kind.HUB && Math.hypot(candidate.chunkX() - x, candidate.chunkZ() - z) <= tuning.hubRadius()).count();
        double freshness = 1.0 / (1 + Math.max(0, now - segment.observedAt()) / (double) tuning.freshMaxAgeMs());
        double priority = Math.max(1, node == null ? 1 : node.score()) * freshness / (1 + hubs)
            / Math.max(1, segment.width()) / (1 + segment.maxGap());
        priority *= 1 + tuning.virginPriority() * segment.virginFraction() + (departure ? tuning.departurePriority() : 0);
        String id = segment.id() + (reverse ? ":B" : ":A");
        grid.putFrontier(new HunterFrontier(id, node == null ? "" : node.id(), segment.id(), target, heading, priority, now));
    }

    public static boolean visited(HunterGrid grid, long key) {
        return visitedWithin(grid, key, 1);
    }

    public static boolean visitedWithin(HunterGrid grid, long key, int chunks) {
        for (int x = -chunks; x <= chunks; x++) for (int z = -chunks; z <= chunks; z++) {
            if (grid.visited(HunterCell.key(HunterCell.x(key) + x, HunterCell.z(key) + z))) return true;
        }
        return false;
    }
}
