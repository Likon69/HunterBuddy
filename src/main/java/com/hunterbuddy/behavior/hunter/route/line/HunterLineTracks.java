package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionPlan;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class HunterLineTracks {
    private static final double ERROR_CELLS = 1;

    private HunterLineTracks() {}

    static HunterLineTrack of(String id, List<Long> oriented, HunterDimension from, double spacing) {
        double factor = from.project(1);
        List<Long> cells = projected(oriented, factor);
        List<Long> vertices = projected(HunterPolyline.simplify(oriented, ERROR_CELLS), factor);
        if (factor < 1) vertices = spaced(vertices, spacing);
        return new HunterLineTrack(id, cells, resampled(vertices, Math.max(factor, spacing)));
    }

    public static List<HunterLineTrack> of(HunterSelectionPlan plan, Map<String, HunterTrailMap.Branch> branches, HunterDimension from, double spacing) {
        List<HunterLineTrack> tracks = new ArrayList<>();
        for (HunterSelectionPlan.Step step : plan.steps()) {
            HunterTrailMap.Branch branch = branches.get(step.id());
            if (step.start() == null || branch == null) continue;
            List<Long> oriented = step.reverse() ? branch.line().reversed() : branch.line();
            int first = oriented.indexOf(step.start()), last = oriented.indexOf(step.end());
            tracks.add(of(step.id(), first >= 0 && last > first ? oriented.subList(first, last + 1) : oriented, from, spacing));
        }
        return List.copyOf(tracks);
    }

    static long nearest(List<Long> cells, double x, double z) {
        long best = cells.getFirst();
        for (long cell : cells) if (Math.hypot(HunterCell.x(cell) - x, HunterCell.z(cell) - z) < Math.hypot(HunterCell.x(best) - x, HunterCell.z(best) - z)) best = cell;
        return best;
    }

    public static double heading(HunterLineTrack track) {
        List<Long> vertices = track.vertices();
        if (vertices.size() < 2) return 0;
        return Math.atan2(HunterCell.z(vertices.get(1)) - HunterCell.z(vertices.getFirst()), HunterCell.x(vertices.get(1)) - HunterCell.x(vertices.getFirst()));
    }

    public static double chunks(List<HunterLineTrack> tracks) {
        return tracks.stream().mapToDouble(track -> HunterPolyline.length(track.vertices())).sum();
    }

    private static List<Long> projected(List<Long> cells, double factor) {
        List<Long> result = new ArrayList<>();
        for (long cell : cells) {
            long next = HunterCell.key(containing(HunterCell.x(cell), factor), containing(HunterCell.z(cell), factor));
            if (result.isEmpty() || result.getLast() != next) result.add(next);
        }
        return result;
    }

    private static int containing(int chunk, double factor) { return (int) Math.floor((chunk * 16 + 8) * factor / 16); }

    private static List<Long> spaced(List<Long> vertices, double spacing) {
        List<Long> kept = new ArrayList<>();
        for (long cell : vertices) if (kept.isEmpty() || HunterPolyline.distance(cell, kept.getLast()) > spacing) kept.add(cell);
        if (kept.getLast() != vertices.getLast()) kept.add(vertices.getLast());
        return kept;
    }

    private static List<Long> resampled(List<Long> vertices, double step) {
        List<Long> result = new ArrayList<>();
        for (long cell : vertices) {
            if (!result.isEmpty()) {
                long from = result.getLast();
                int parts = (int) Math.ceil(HunterPolyline.distance(from, cell) / step);
                for (int part = 1; part < parts; part++) {
                    double t = (double) part / parts;
                    long mid = HunterCell.key((int) Math.round(HunterCell.x(from) + (HunterCell.x(cell) - HunterCell.x(from)) * t),
                        (int) Math.round(HunterCell.z(from) + (HunterCell.z(cell) - HunterCell.z(from)) * t));
                    if (result.getLast() != mid) result.add(mid);
                }
            }
            if (result.isEmpty() || result.getLast() != cell) result.add(cell);
        }
        return result;
    }
}
