package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.LongPredicate;

public final class HunterSelectionCorridor {
    private HunterSelectionCorridor() {}

    static Set<Long> of(HunterTrailMap.Branch branch, HunterSelectionPlan.Step step) {
        List<Long> line = step.reverse() ? branch.line().reversed() : branch.line();
        int start = line.indexOf(step.start()), end = line.indexOf(step.end());
        if (start < 0 || end < start) return Set.of();
        return widen(line.subList(start, end + 1), branch.width());
    }

    public static Set<Long> widen(List<Long> line, double width) {
        int radius = reach(width);
        Set<Long> cells = new HashSet<>();
        for (long cell : line) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) cells.add(HunterCell.key(HunterCell.x(cell) + dx, HunterCell.z(cell) + dz));
            }
        }
        return cells;
    }

    private static final int UNKNOWN_REACH = 6;

    public static int reach(double width) { return width > 0 ? (int) Math.ceil(width) + 1 : UNKNOWN_REACH; }

    public static final double BAND_MARGIN = 2;

    public static Set<Long> band(List<Long> axis, double width, LongPredicate trail, double closing) {
        Set<Long> near = widen(axis, width + BAND_MARGIN);
        Set<Long> component = new HashSet<>();
        List<Long> stack = new ArrayList<>();
        for (long cell : axis) if (trail.test(cell) && component.add(cell)) stack.add(cell);
        while (!stack.isEmpty()) {
            long cell = stack.removeLast();
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                long next = HunterCell.key(HunterCell.x(cell) + dx, HunterCell.z(cell) + dz);
                if (near.contains(next) && trail.test(next) && component.add(next)) stack.add(next);
            }
        }
        double radius = Math.min(closing, width / 2);
        return radius > 0 && !component.isEmpty() ? new HunterBandMask(component, (int) Math.ceil(radius) + HunterBandMask.BORDER).closed(radius).asCells() : component;
    }
}
