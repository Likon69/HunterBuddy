package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class HunterLineCut {
    private static final int INDEX_CHUNKS = 16;

    private HunterLineCut() {}

    private record Cut(int track, int vertex) {}

    static List<HunterLineTrack> atClosest(List<HunterLineTrack> tracks, double x, double z, int view) {
        Cut cut = nearestCut(tracks, x, z, view);
        if (cut == null) return tracks;
        List<HunterLineTrack> result = new ArrayList<>(tracks);
        HunterLineTrack track = tracks.get(cut.track());
        LongSet before = cellsBefore(track, cut.vertex());
        result.set(cut.track(), behind(track, cut.vertex(), before));
        result.add(cut.track() + 1, ahead(track, cut.vertex(), before));
        return List.copyOf(result);
    }

    private static Cut nearestCut(List<HunterLineTrack> tracks, double x, double z, int view) {
        Cut best = null;
        double nearest = Double.POSITIVE_INFINITY;
        for (int at = 0; at < tracks.size(); at++) {
            List<Long> vertices = tracks.get(at).vertices();
            List<HunterRouteKind> kinds = tracks.get(at).kinds();
            for (int index = 0; index < vertices.size(); index++) {
                double distance = distance(vertices.get(index), x, z);
                if (distance >= nearest || kinds.get(index).point()) continue;
                nearest = distance;
                best = new Cut(at, index);
            }
        }
        if (best == null) return null;
        List<Long> vertices = tracks.get(best.track()).vertices();
        boolean end = best.vertex() == 0 || best.vertex() == vertices.size() - 1;
        boolean shortBehind = HunterPolyline.length(vertices.subList(0, best.vertex() + 1)) <= view;
        boolean shortAhead = HunterPolyline.length(vertices.subList(best.vertex(), vertices.size())) <= view;
        return end || shortBehind || shortAhead ? null : best;
    }

    private static HunterLineTrack behind(HunterLineTrack track, int vertex, LongSet before) {
        List<Long> vertices = track.vertices().subList(0, vertex + 1);
        return new HunterLineTrack(track.id(), cells(track.cells(), before, true), vertices.reversed(), cells(track.reachable(), before, true),
            HunterRouteKind.reversedPath(track.kinds().subList(0, vertex + 1)), cells(track.detour(), before, true));
    }

    private static HunterLineTrack ahead(HunterLineTrack track, int vertex, LongSet before) {
        return new HunterLineTrack(track.id(), cells(track.cells(), before, false), track.vertices().subList(vertex, track.vertices().size()),
            cells(track.reachable(), before, false), track.kinds().subList(vertex, track.kinds().size()), cells(track.detour(), before, false));
    }

    private static LongSet cellsBefore(HunterLineTrack track, int vertex) {
        List<Long> vertices = track.vertices();
        Map<Long, List<Integer>> segments = segments(vertices);
        LongSet before = new LongOpenHashSet();
        for (long cell : track.cells()) if (cursor(vertices, segments, cell) < vertex) before.add(cell);
        return before;
    }

    private static Map<Long, List<Integer>> segments(List<Long> vertices) {
        Map<Long, List<Integer>> segments = new HashMap<>();
        for (int at = 1; at < vertices.size(); at++) {
            long from = vertices.get(at - 1), to = vertices.get(at);
            int minX = Math.floorDiv(Math.min(HunterCell.x(from), HunterCell.x(to)), INDEX_CHUNKS);
            int maxX = Math.floorDiv(Math.max(HunterCell.x(from), HunterCell.x(to)), INDEX_CHUNKS);
            int minZ = Math.floorDiv(Math.min(HunterCell.z(from), HunterCell.z(to)), INDEX_CHUNKS);
            int maxZ = Math.floorDiv(Math.max(HunterCell.z(from), HunterCell.z(to)), INDEX_CHUNKS);
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    segments.computeIfAbsent(HunterCell.key(x, z), key -> new ArrayList<>()).add(at);
                }
            }
        }
        return segments;
    }

    private static double cursor(List<Long> vertices, Map<Long, List<Integer>> segments, long cell) {
        if (vertices.size() < 2) return 0;
        int reach = INDEX_CHUNKS;
        while (true) {
            int best = -1;
            double nearest = Double.POSITIVE_INFINITY, along = 0;
            for (int x = Math.floorDiv(HunterCell.x(cell) - reach, INDEX_CHUNKS); x <= Math.floorDiv(HunterCell.x(cell) + reach, INDEX_CHUNKS); x++) {
                for (int z = Math.floorDiv(HunterCell.z(cell) - reach, INDEX_CHUNKS); z <= Math.floorDiv(HunterCell.z(cell) + reach, INDEX_CHUNKS); z++) {
                    for (int at : segments.getOrDefault(HunterCell.key(x, z), List.of())) {
                        double[] hit = reach(vertices.get(at - 1), vertices.get(at), cell);
                        if (hit[0] < nearest || hit[0] == nearest && at < best) {
                            nearest = hit[0];
                            along = hit[1];
                            best = at;
                        }
                    }
                }
            }
            if (best >= 0 && nearest <= reach) return best - 1 + along;
            reach = best < 0 ? reach * 2 : (int) Math.ceil(nearest);
        }
    }

    private static double[] reach(long from, long to, long cell) {
        double dx = HunterCell.x(to) - HunterCell.x(from), dz = HunterCell.z(to) - HunterCell.z(from);
        double square = dx * dx + dz * dz;
        double toward = (HunterCell.x(cell) - HunterCell.x(from)) * dx + (HunterCell.z(cell) - HunterCell.z(from)) * dz;
        double t = square == 0 ? 0 : Math.clamp(toward / square, 0, 1);
        return new double[] {Math.hypot(HunterCell.x(cell) - HunterCell.x(from) - t * dx, HunterCell.z(cell) - HunterCell.z(from) - t * dz), t};
    }

    private static List<Long> cells(List<Long> cells, LongSet before, boolean behind) {
        return cells.stream().filter(cell -> before.contains(cell.longValue()) == behind).toList();
    }

    private static double distance(long cell, double x, double z) { return Math.hypot(HunterCell.x(cell) - x, HunterCell.z(cell) - z); }
}
