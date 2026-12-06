package com.hunterbuddy.behavior.hunter.trail.topology;

import com.hunterbuddy.behavior.hunter.journal.trace.HunterTopologyTrace;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTuning;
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

public final class HunterTopology {
    private final HunterSkeleton skeleton = new HunterSkeleton();
    private final HunterLineFit fitter = new HunterLineFit();
    private final HunterSquareDetector squares = new HunterSquareDetector();
    private final HunterPassageDetector passages = new HunterPassageDetector();
    private final HunterSquareBump bumps = new HunterSquareBump();

    public HunterTopologyResult analyze(HunterDimension dimension, Map<Long, HunterCell> cells,
                                         int x, int z, int vd, HunterTuning tuning, long now) {
        HunterTopologyTrace trace = new HunterTopologyTrace(tuning, vd);
        List<HunterSegment> segments = new ArrayList<>();
        List<List<Long>> refused = new ArrayList<>();
        List<HunterTopologyLink> links = new ArrayList<>();
        List<HunterNode> nodes = new ArrayList<>(squares.detect(dimension, cells, x, z, tuning.radius(), tuning, now, trace));
        for (HunterNode square : nodes) {
            if (square.square() == HunterNode.Square.SQUARE_PORTAL_112) square.noteArrival(bumps.find(square, cells, vd == 0 ? 4 : vd));
        }
        nodes.addAll(passages.detect(dimension, cells, x, z, tuning.radius(), tuning, now));
        Map<Long, Integer> widths = new HashMap<>();
        Map<ChunkEra, Set<Long>> filled = new EnumMap<>(ChunkEra.class);
        long known = cells.values().stream().filter(cell -> cell.era() != ChunkEra.UNSEEN).count();
        long old = cells.values().stream().filter(cell -> cell.era() == ChunkEra.OLD_112).count();
        boolean dense = known > 0 && (double) old / known > tuning.denseOldRatio();
        boolean hasEraCells = false;
        boolean hasSkeleton = false;
        for (ChunkEra era : List.of(ChunkEra.OLD_112, ChunkEra.MODERN_STORED)) {
            Set<Long> mask = new HashSet<>();
            cells.forEach((key, cell) -> { if (cell.era() == era) mask.add(key); });
            hasEraCells |= !mask.isEmpty();
            Set<Long> holes = holes(cells, mask, tuning.stopMaxLength() * tuning.stopMaxLength());
            mask.addAll(holes);
            filled.put(era, holes);
            Set<Long> pixels = skeleton.thin(mask);
            hasSkeleton |= !pixels.isEmpty();
            bridge(pixels, mask, vd, tuning);
            Map<Long, List<Long>> neighbors = new HashMap<>();
            for (long key : pixels) neighbors.put(key, skeleton.neighbors(pixels, key));
            Map<Long, Long> vertices = vertices(neighbors);
            Set<Edge> used = new HashSet<>();
            Map<Long, List<HunterSegment>> incident = new HashMap<>();
            for (long start : vertices.keySet().stream().sorted().toList()) {
                for (long next : neighbors.get(start)) {
                    if (vertices.getOrDefault(next, Long.MIN_VALUE).equals(vertices.get(start))) continue;
                    if (!used.add(Edge.of(start, next))) continue;
                    List<Long> path = new ArrayList<>();
                    path.add(start);
                    long previous = start;
                    long current = next;
                    while (true) {
                        path.add(current);
                        if (vertices.containsKey(current)) break;
                        List<Long> following = neighbors.get(current);
                        if (following.size() != 2) break;
                        long after = following.getFirst() == previous ? following.get(1) : following.getFirst();
                        if (!used.add(Edge.of(current, after))) break;
                        previous = current;
                        current = after;
                    }
                    List<HunterSegment> fitted = new ArrayList<>();
                    fitPieces(path, cells, era, tuning, now, new Chain(fitted, links), refused, trace.era(era).initial(), trace.era(era).recursive());
                    segments.addAll(fitted);
                    if (!fitted.isEmpty()) {
                        incident.computeIfAbsent(vertices.get(start), ignored -> new ArrayList<>()).add(fitted.getFirst());
                        if (vertices.containsKey(current)) incident.computeIfAbsent(vertices.get(current), ignored -> new ArrayList<>()).add(fitted.getLast());
                    }
                }
            }
            for (Map.Entry<Long, List<HunterSegment>> entry : incident.entrySet()) {
                if (dense) continue;
                long center = entry.getKey();
                List<HunterSegment> connected = entry.getValue().stream().distinct().toList();
                List<Double> headings = distinctHeadings(center, connected, tuning.crossingAngle());
                HunterNode.Kind kind = null;
                if (headings.size() >= tuning.hubSegments() && quadrants(headings) >= 3) kind = HunterNode.Kind.HUB;
                else if (headings.size() >= 4) kind = HunterNode.Kind.CROSSING;
                else if (headings.size() == 3) kind = HunterNode.Kind.FORK;
                else if (headings.size() == 1 && confirmedEnd(center, connected.getFirst(), cells, era, vd, tuning, trace.era(era).end())) kind = HunterNode.Kind.END;
                if (kind != null) {
                    HunterNode node = new HunterNode(dimension, HunterCell.x(center), HunterCell.z(center), kind,
                        HunterNode.Square.NONE, 0, era, connected.stream().map(HunterSegment::id).toList(), now);
                    node.noteConfirmedEnd(kind == HunterNode.Kind.END);
                    nodes.add(node);
                }
            }
            if (era == ChunkEra.OLD_112) {
                for (HunterSegment segment : segments) {
                    if (segment.era() != era) continue;
                    if (Math.abs(Math.IEEEremainder(segment.heading(), Math.PI / 2)) > Math.toRadians(tuning.widthAxisAngle())) continue;
                    List<Long> line = segment.centerline();
                    for (int i = 3; i + 3 < line.size(); i += 3) {
                        long key = line.get(i);
                        double width = fitter.width(key, segment.heading(), cells, era);
                        int rounded = (int) Math.round(width);
                        if (width > 0 && rounded % 2 == 1 && rounded >= 3 && rounded <= 65) widths.put(key, rounded);
                    }
                }
            }
        }
        if (!dense) {
            new HunterHubDetector().detect(nodes, segments, tuning, now);
            nodes.addAll(new HunterStopDetector().detect(dimension, segments, cells, filled, vd == 0 ? 4 : vd, tuning, now, trace));
        }
        String noSegment = dense || !segments.isEmpty() ? "" : !hasEraCells ? "no-era-cells"
            : !hasSkeleton ? "empty-skeleton" : "no-fitted-segments";
        return new HunterTopologyResult(dimension, x, z, tuning.radius(), List.copyOf(segments), List.copyOf(nodes), Map.copyOf(widths), dense, noSegment,
            trace.describe(), List.copyOf(refused), dense ? List.of() : List.copyOf(links));
    }

    private Set<Long> holes(Map<Long, HunterCell> cells, Set<Long> mask, int area) {
        Set<Long> filled = new HashSet<>();
        Set<Long> seen = new HashSet<>();
        for (Map.Entry<Long, HunterCell> entry : cells.entrySet()) {
            long start = entry.getKey();
            if (mask.contains(start) || entry.getValue().era() == ChunkEra.UNSEEN || seen.contains(start)) continue;
            Set<Long> component = new HashSet<>();
            Deque<Long> pending = new ArrayDeque<>();
            component.add(start);
            pending.add(start);
            boolean closed = true;
            while (!pending.isEmpty()) {
                long cell = pending.removeFirst();
                for (long next : orthogonal(cell)) {
                    if (mask.contains(next) || component.contains(next)) continue;
                    HunterCell known = cells.get(next);
                    if (known == null || known.era() == ChunkEra.UNSEEN) {
                        closed = false;
                        continue;
                    }
                    component.add(next);
                    pending.addLast(next);
                }
            }
            seen.addAll(component);
            if (closed && component.size() <= area) filled.addAll(component);
        }
        return filled;
    }

    private static List<Long> orthogonal(long cell) {
        int x = HunterCell.x(cell);
        int z = HunterCell.z(cell);
        return List.of(HunterCell.key(x + 1, z), HunterCell.key(x - 1, z), HunterCell.key(x, z + 1), HunterCell.key(x, z - 1));
    }

    private static final class Chain {
        private final List<HunterSegment> kept;
        private final List<HunterTopologyLink> links;
        private HunterSegment last;
        private boolean gap;

        Chain(List<HunterSegment> kept, List<HunterTopologyLink> links) {
            this.kept = kept;
            this.links = links;
        }

        void keep(HunterSegment segment) {
            if (gap && last != null) links.add(new HunterTopologyLink(last.id(), segment.id(), last.centerline().getLast()));
            gap = false;
            last = segment;
            kept.add(segment);
        }

        void refuse() { gap = true; }
    }

    private void fitPieces(List<Long> path, Map<Long, HunterCell> cells, ChunkEra era,
                           HunterTuning tuning, long now, Chain result, List<List<Long>> refused,
                           HunterTopologyTrace.Fit trace, HunterTopologyTrace.Fit recursive) {
        HunterSegment fitted = fitter.fit(path, cells, era, tuning, now, trace);
        if (fitted != null) {
            result.keep(fitted);
            return;
        }
        if (path.size() < tuning.minSpan()) {
            refused.add(List.copyOf(path));
            result.refuse();
            return;
        }
        int cut = fitter.farthest(path);
        fitPieces(path.subList(0, cut + 1), cells, era, tuning, now, result, refused, recursive, recursive);
        fitPieces(path.subList(cut, path.size()), cells, era, tuning, now, result, refused, recursive, recursive);
    }

    private Map<Long, Long> vertices(Map<Long, List<Long>> neighbors) {
        Set<Long> candidates = new HashSet<>();
        neighbors.forEach((key, adjacent) -> { if (adjacent.size() != 2) candidates.add(key); });
        Map<Long, Long> result = new HashMap<>();
        for (long key : candidates.stream().sorted().toList()) {
            if (result.containsKey(key)) continue;
            Deque<Long> pending = new ArrayDeque<>();
            pending.add(key);
            result.put(key, key);
            while (!pending.isEmpty()) {
                long current = pending.removeFirst();
                if (neighbors.get(current).size() < 3) continue;
                for (long next : neighbors.get(current)) {
                    if (candidates.contains(next) && neighbors.get(next).size() >= 3 && !result.containsKey(next)) {
                        result.put(next, key);
                        pending.add(next);
                    }
                }
            }
        }
        if (result.isEmpty() && !neighbors.isEmpty()) {
            long key = neighbors.keySet().stream().min(Comparator.naturalOrder()).orElseThrow();
            result.put(key, key);
        }
        return result;
    }

    private void bridge(Set<Long> pixels, Set<Long> mask, int vd, HunterTuning tuning) {
        List<Long> ends = pixels.stream().filter(key -> skeleton.neighbors(pixels, key).size() == 1).sorted().toList();
        List<Bridge> candidates = new ArrayList<>();
        int search = Math.max(2 * vd, tuning.minGap() * 3);
        for (int i = 0; i < ends.size(); i++) for (int j = i + 1; j < ends.size(); j++) {
            long a = ends.get(i);
            long b = ends.get(j);
            double dx = HunterCell.x(b) - HunterCell.x(a);
            double dz = HunterCell.z(b) - HunterCell.z(a);
            double distance = Math.hypot(dx, dz);
            if (distance > search + 65 || distance < 2) continue;
            double[] da = outward(pixels, a);
            double[] db = outward(pixels, b);
            if ((da[0] * dx + da[1] * dz) / distance < 0.95 || (-db[0] * dx - db[1] * dz) / distance < 0.95) continue;
            if (Math.abs(-da[1] * dx + da[0] * dz) > 2 || Math.abs(-db[1] * dx + db[0] * dz) > 2) continue;
            List<Long> line = interpolate(a, b);
            int maxGap = 0;
            int run = 0;
            for (long key : line) {
                run = mask.contains(key) ? 0 : run + 1;
                maxGap = Math.max(maxGap, run);
            }
            if (maxGap > 0 && maxGap <= search) candidates.add(new Bridge(a, b, line, maxGap, distance));
        }
        double median = candidates.size() >= 2
            ? HunterLineFit.median(candidates.stream().map(candidate -> (double) candidate.gap()).toList()) : 0;
        double tolerance = Math.max(tuning.minGap(), tuning.gapMultiplier() * median);
        Set<Long> joined = new HashSet<>();
        for (Bridge bridge : candidates.stream().sorted(Comparator.comparingDouble(Bridge::distance)).toList()) {
            if (bridge.gap() > tolerance || joined.contains(bridge.a()) || joined.contains(bridge.b())) continue;
            pixels.addAll(bridge.line());
            joined.add(bridge.a());
            joined.add(bridge.b());
        }
    }

    private double[] outward(Set<Long> pixels, long end) {
        long current = end;
        long previous = Long.MIN_VALUE;
        for (int i = 0; i < 6; i++) {
            List<Long> adjacent = skeleton.neighbors(pixels, current);
            adjacent.remove(previous);
            if (adjacent.size() != 1) break;
            previous = current;
            current = adjacent.getFirst();
        }
        double dx = HunterCell.x(end) - HunterCell.x(current);
        double dz = HunterCell.z(end) - HunterCell.z(current);
        double length = Math.hypot(dx, dz);
        return length == 0 ? new double[]{0, 0} : new double[]{dx / length, dz / length};
    }

    public static List<Long> interpolate(long a, long b) {
        int dx = HunterCell.x(b) - HunterCell.x(a);
        int dz = HunterCell.z(b) - HunterCell.z(a);
        int steps = Math.max(Math.abs(dx), Math.abs(dz));
        List<Long> result = new ArrayList<>(steps + 1);
        for (int i = 0; i <= steps; i++) {
            double fraction = steps == 0 ? 0 : (double) i / steps;
            result.add(HunterCell.key(HunterCell.x(a) + (int) Math.round(dx * fraction),
                HunterCell.z(a) + (int) Math.round(dz * fraction)));
        }
        return result;
    }

    private List<Double> distinctHeadings(long center, List<HunterSegment> connected, double minimumAngle) {
        List<Double> result = new ArrayList<>();
        for (HunterSegment segment : connected) {
            long a = segment.centerline().getFirst();
            long b = segment.centerline().getLast();
            long far = distance(center, a) > distance(center, b) ? a : b;
            double heading = Math.atan2(HunterCell.z(far) - HunterCell.z(center), HunterCell.x(far) - HunterCell.x(center));
            if (result.stream().noneMatch(other -> Math.abs(Math.IEEEremainder(heading - other, 2 * Math.PI)) < Math.toRadians(minimumAngle))) result.add(heading);
        }
        return result;
    }

    private int quadrants(List<Double> headings) {
        return (int) headings.stream().map(angle -> (int) Math.floor((angle + Math.PI) / (Math.PI / 2)) % 4).distinct().count();
    }

    private boolean confirmedEnd(long center, HunterSegment segment, Map<Long, HunterCell> cells,
                                  ChunkEra era, int vd, HunterTuning tuning, HunterTopologyTrace.End trace) {
        long other = distance(center, segment.centerline().getFirst()) > distance(center, segment.centerline().getLast())
            ? segment.centerline().getFirst() : segment.centerline().getLast();
        double dx = HunterCell.x(center) - HunterCell.x(other);
        double dz = HunterCell.z(center) - HunterCell.z(other);
        double length = Math.hypot(dx, dz);
        if (length == 0) { trace.noteZeroLength(); return false; }
        dx /= length;
        dz /= length;
        int tolerance = (int) Math.ceil(Math.max(tuning.minGap(), tuning.gapMultiplier() * segment.gapMedian()));
        int search = Math.max(2 * vd, tolerance + 1) + (int) Math.ceil(segment.width() / 2);
        boolean reachedBorder = false;
        int empty = 0;
        for (int step = 1; step <= search; step++) {
            boolean continuation = false;
            for (int lateral = -2; lateral <= 2; lateral++) {
                int x = (int) Math.round(HunterCell.x(center) + dx * step - dz * lateral);
                int z = (int) Math.round(HunterCell.z(center) + dz * step + dx * lateral);
                HunterCell cell = cells.get(HunterCell.key(x, z));
                if (cell == null || cell.era() == ChunkEra.UNSEEN) { trace.noteUnknown(); return false; }
                continuation |= cell.era() == era;
            }
            if (continuation && reachedBorder) { trace.noteResumed(); return false; }
            if (!continuation) {
                reachedBorder = true;
                empty++;
            }
        }
        if (empty <= tolerance) trace.noteNotEnoughEmpty();
        return empty > tolerance;
    }

    private double distance(long a, long b) {
        return Math.hypot(HunterCell.x(a) - HunterCell.x(b), HunterCell.z(a) - HunterCell.z(b));
    }

    private record Edge(long a, long b) {
        private static Edge of(long a, long b) {
            return new Edge(Math.min(a, b), Math.max(a, b));
        }
    }

    private record Bridge(long a, long b, List<Long> line, int gap, double distance) {
    }
}
