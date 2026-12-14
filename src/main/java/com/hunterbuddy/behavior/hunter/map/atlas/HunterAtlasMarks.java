package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterTopology;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class HunterAtlasMarks {
    static final String EXIT_PREFIX = HunterAtlas.EXIT_PREFIX;
    static final String END_PREFIX = HunterAtlas.END_PREFIX;

    private HunterAtlasMarks() {}

    static boolean route(HunterAtlasData.Mark mark) {
        return mark.marker() == HunterAtlasData.Marker.CANDIDATE
            || mark.marker() == HunterAtlasData.Marker.FRONTIER && mark.id().startsWith(EXIT_PREFIX);
    }

    static boolean legacy(HunterAtlasData.Mark mark) {
        return mark.marker() == HunterAtlasData.Marker.FRONTIER && !mark.id().startsWith(EXIT_PREFIX)
            || mark.marker() == HunterAtlasData.Marker.CLOSED && !mark.id().startsWith(END_PREFIX);
    }

    static String key(HunterAtlasData.Mark mark) {
        return switch (mark.marker()) {
            case BOT_PORTAL, USER_PORTAL, PORTAL, USED_PORTAL, REFUSED_BOT_PORTAL, REFUSED_USER_PORTAL, REFUSED_PORTAL, REFUSED_USED_PORTAL -> "portal:" + mark.id();
            default -> mark.marker() + ":" + mark.id();
        };
    }

    record Piece(long tile, List<Long> points) {}

    static Map<String, Double> versions(Map<Long, Map<String, HunterAtlasData.Line>> tiles) {
        Map<String, Double> lengths = new HashMap<>();
        Set<String> mixed = new HashSet<>();
        for (var lines : tiles.values()) for (var line : lines.values()) {
            double length = line.summary().blocks();
            Double prior = lengths.putIfAbsent(line.id(), length);
            if (prior != null && prior != length) mixed.add(line.id());
        }
        Map<String, Map<Double, List<Piece>>> variants = new HashMap<>();
        tiles.forEach((key, lines) -> lines.forEach((id, line) -> {
            if (!mixed.contains(id)) return;
            var pieces = variants.computeIfAbsent(id, ignored -> new HashMap<>())
                .computeIfAbsent(line.summary().blocks(), ignored -> new ArrayList<>());
            for (var points : line.levels().getFirst()) pieces.add(new Piece(key, points));
        }));
        Map<String, Double> versions = new HashMap<>();
        variants.forEach((id, candidates) -> {
            var complete = candidates.entrySet().stream().filter(entry -> !join(entry.getValue()).isEmpty()).toList();
            if (complete.size() == 1) versions.put(id, complete.getFirst().getKey());
        });
        return Map.copyOf(versions);
    }

    static boolean current(HunterAtlasData.Line line, Map<String, Double> versions) {
        Double length = versions.get(line.id());
        return length == null || length == line.summary().blocks();
    }

    static List<Long> join(List<Piece> pieces) {
        Map<Long, List<Piece>> remaining = new LinkedHashMap<>();
        Piece current = null;
        for (Piece piece : pieces) {
            if (piece.points().size() < 2) return List.of();
            if (HunterAtlasData.tile(piece.points().getFirst()) == piece.tile()) {
                if (current != null) return List.of();
                current = piece;
            } else remaining.computeIfAbsent(piece.tile(), ignored -> new ArrayList<>()).add(piece);
        }
        if (current == null) return List.of();
        List<Long> cells = new ArrayList<>();
        cells.add(current.points().getFirst());
        for (int i = 0; i < pieces.size(); i++) {
            List<Long> points = current.points();
            long end = points.getLast();
            long nextTile = HunterAtlasData.tile(end);
            boolean last = nextTile == current.tile();
            for (int at = 1; at < points.size() - (last ? 0 : 1); at++) append(cells, points.get(at));
            if (last) return i + 1 == pieces.size() ? List.copyOf(cells) : List.of();
            List<Piece> candidates = remaining.get(nextTile);
            if (candidates == null) return List.of();
            Piece next = null;
            for (Piece candidate : candidates) {
                long start = candidate.points().getFirst();
                if (HunterAtlasData.tile(start) != current.tile() || HunterFrontPath.cellsApart(end, start) != 1) continue;
                if (next != null) return List.of();
                next = candidate;
            }
            if (next == null) return List.of();
            candidates.remove(next);
            append(cells, next.points().getFirst());
            append(cells, end);
            current = next;
        }
        return List.of();
    }

    private static void append(List<Long> cells, long point) {
        List<Long> segment = HunterTopology.interpolate(cells.getLast(), point);
        cells.addAll(segment.subList(1, segment.size()));
    }

    static Map<Long, List<List<Long>>> split(List<Long> points) {
        Map<Long, List<List<Long>>> tiles = new LinkedHashMap<>();
        List<Long> run = new ArrayList<>();
        long owner = HunterAtlasData.tile(points.getFirst());
        run.add(points.getFirst());
        for (int i = 1; i < points.size(); i++) {
            long from = points.get(i - 1);
            long to = points.get(i);
            int dx = HunterCell.x(to) - HunterCell.x(from);
            int dz = HunterCell.z(to) - HunterCell.z(from);
            int samples = Math.max(1, Math.max(Math.abs(dx), Math.abs(dz)));
            for (int sample = 1; sample <= samples; sample++) {
                double fraction = (double) sample / samples;
                long cell = HunterCell.key(HunterCell.x(from) + (int) Math.round(dx * fraction), HunterCell.z(from) + (int) Math.round(dz * fraction));
                long next = HunterAtlasData.tile(cell);
                if (next != owner) {
                    long previous = run.getLast();
                    run.add(cell);
                    tiles.computeIfAbsent(owner, key -> new ArrayList<>()).add(List.copyOf(run));
                    run = new ArrayList<>(); run.add(previous);
                    owner = next;
                }
                if (run.getLast() != cell) run.add(cell);
            }
        }
        if (run.size() > 1) tiles.computeIfAbsent(owner, key -> new ArrayList<>()).add(List.copyOf(run));
        return tiles;
    }
}
