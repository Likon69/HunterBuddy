package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class HunterSelectionCorridor {
    private HunterSelectionCorridor() {}

    static Set<Long> of(HunterTrailMap.Branch branch, HunterSelectionPlan.Step step) {
        List<Long> line = step.reverse() ? branch.line().reversed() : branch.line();
        int start = line.indexOf(step.start()), end = line.indexOf(step.end());
        if (start < 0 || end < start) return Set.of();
        return widen(line.subList(start, end + 1), branch.width());
    }

    static Set<Long> widen(List<Long> line, double width) {
        int radius = (int) Math.ceil(Math.max(0, width) / 2) + 1;
        Set<Long> cells = new HashSet<>();
        for (long cell : line) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) cells.add(HunterCell.key(HunterCell.x(cell) + dx, HunterCell.z(cell) + dz));
            }
        }
        return cells;
    }
}
