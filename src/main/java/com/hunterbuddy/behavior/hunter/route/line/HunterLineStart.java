package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.List;
import java.util.Locale;

final class HunterLineStart {
    private HunterLineStart() {}

    static int start() { return 0; }

    static int closest(List<Long> cells, double x, double z) {
        int best = 0;
        for (int at = 1; at < cells.size(); at++) if (distance(cells.get(at), x, z) < distance(cells.get(best), x, z)) best = at;
        return best;
    }

    static int behindSkipped(List<Long> cells, double x, double z, double heading) {
        int start = closest(cells, x, z);
        while (start < cells.size() - 1 && alongHeading(cells.get(start), x, z, heading) < 0) start++;
        return start - closest(cells, x, z);
    }

    static double along(long cell, double x, double z, double heading) {
        return (HunterCell.x(cell) - x) * Math.cos(heading) + (HunterCell.z(cell) - z) * Math.sin(heading);
    }

    static double lateral(long cell, double x, double z, double heading) {
        return -(HunterCell.x(cell) - x) * Math.sin(heading) + (HunterCell.z(cell) - z) * Math.cos(heading);
    }

    static String describe(List<Long> cells, double x, double z, double heading) {
        long first = cells.getFirst();
        long last = cells.getLast();
        return String.format(Locale.ROOT, "closest=%d behindSkipped=%d heading=%.0f alongFirst=%.1f lateralFirst=%.1f alongLast=%.1f lateralLast=%.1f",
            closest(cells, x, z), behindSkipped(cells, x, z, heading), Math.toDegrees(heading), along(first, x, z, heading), lateral(first, x, z, heading),
            along(last, x, z, heading), lateral(last, x, z, heading));
    }

    private static double alongHeading(long cell, double x, double z, double heading) { return Math.cos(Math.atan2(HunterCell.z(cell) - z, HunterCell.x(cell) - x) - heading); }

    private static double distance(long cell, double x, double z) { return Math.hypot(HunterCell.x(cell) - x, HunterCell.z(cell) - z); }
}
