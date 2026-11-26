package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.List;

final class HunterSelectionTwins {
    private final LongSet reached = new LongOpenHashSet();

    boolean covers(List<Long> axis) {
        for (long cell : axis) if (!reached.contains(cell)) return false;
        return !axis.isEmpty();
    }

    void keep(List<Long> axis, double width) {
        double halfWidth = width / 2;
        int radius = (int) Math.ceil(halfWidth);
        for (long cell : axis) {
            for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
                if (Math.hypot(dx, dz) <= halfWidth) reached.add(HunterCell.key(HunterCell.x(cell) + dx, HunterCell.z(cell) + dz));
            }
        }
    }
}
