package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionChains;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class HunterCrossHalf {
    private HunterCrossHalf() {}

    public static HunterSelectionChains.Axis of(HunterSelectionChains.Axis branch, long click, double heading) {
        List<Long> oriented = new ArrayList<>(branch.cells());
        int near = nearest(oriented, click);
        long before = oriented.get(Math.max(0, near - 1)), after = oriented.get(Math.min(oriented.size() - 1, near + 1));
        if (Math.cos(Math.atan2(HunterCell.z(after) - HunterCell.z(before), HunterCell.x(after) - HunterCell.x(before)) - heading) < 0) Collections.reverse(oriented);
        return new HunterSelectionChains.Axis(branch.id(), new ArrayList<>(oriented.subList(nearest(oriented, click), oriented.size())), branch.width());
    }

    static int nearest(List<Long> cells, long target) {
        int best = 0;
        for (int at = 1; at < cells.size(); at++) {
            if (Math.hypot(HunterCell.x(cells.get(at)) - HunterCell.x(target), HunterCell.z(cells.get(at)) - HunterCell.z(target))
                < Math.hypot(HunterCell.x(cells.get(best)) - HunterCell.x(target), HunterCell.z(cells.get(best)) - HunterCell.z(target))) best = at;
        }
        return best;
    }
}
