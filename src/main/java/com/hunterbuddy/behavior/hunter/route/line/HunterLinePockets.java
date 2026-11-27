package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class HunterLinePockets {
    private static final int MAX_SIZES_LOGGED = 10;

    record Result(int corridor, int reachable, int unplanned, List<Integer> sizes, int atEnds) {}

    private HunterLinePockets() {}

    static Result of(HunterLineTrack track, int view) {
        LongSet reached = new LongOpenHashSet(track.reachable());
        LongSet open = new LongOpenHashSet();
        for (long cell : track.cells()) if (!reached.contains(cell)) open.add(cell);
        int unplanned = open.size();
        List<Integer> sizes = new ArrayList<>();
        int atEnds = 0;
        while (!open.isEmpty()) {
            List<Long> pocket = component(open);
            sizes.add(pocket.size());
            if (touchesAnEnd(pocket, track.vertices(), view)) atEnds++;
        }
        sizes.sort(Comparator.reverseOrder());
        return new Result(track.cells().size(), reached.size(), unplanned, sizes, atEnds);
    }

    static String describe(int trace, int traces, Result result, double ms) {
        return "LINE_POCKETS trace=" + trace + "/" + traces + " corridor=" + result.corridor() + " reachable=" + result.reachable() + " unplanned=" + result.unplanned()
            + " pockets=" + result.sizes().size() + " sizes=" + result.sizes().subList(0, Math.min(MAX_SIZES_LOGGED, result.sizes().size())) + " atEnds=" + result.atEnds() + String.format(java.util.Locale.ROOT, " ms=%.1f", ms);
    }

    private static List<Long> component(LongSet open) {
        long first = open.iterator().nextLong();
        open.remove(first);
        List<Long> pocket = new ArrayList<>();
        List<Long> stack = new ArrayList<>(List.of(first));
        while (!stack.isEmpty()) {
            long cell = stack.removeLast();
            pocket.add(cell);
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                long next = HunterCell.key(HunterCell.x(cell) + dx, HunterCell.z(cell) + dz);
                if (open.remove(next)) stack.add(next);
            }
        }
        return pocket;
    }

    private static boolean touchesAnEnd(List<Long> pocket, List<Long> vertices, int view) {
        if (vertices.isEmpty()) return false;
        long first = vertices.getFirst(), last = vertices.getLast();
        for (long cell : pocket) if (HunterPolyline.distance(cell, first) <= view + 1 || HunterPolyline.distance(cell, last) <= view + 1) return true;
        return false;
    }
}
