package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.List;
import java.util.function.LongPredicate;

final class HunterSelectionSeen {
    private final LongOpenHashSet candidates;
    private final LongOpenHashSet seen = new LongOpenHashSet();

    private HunterSelectionSeen(LongOpenHashSet candidates) { this.candidates = candidates; }

    static HunterSelectionSeen of(List<Long> line) { return new HunterSelectionSeen(new LongOpenHashSet(line)); }

    void mark(double x, double z, double radius, LongPredicate loaded) {
        for (LongIterator cells = candidates.iterator(); cells.hasNext();) {
            long cell = cells.nextLong();
            if (!seen.contains(cell) && Math.hypot(HunterCell.x(cell) + .5 - x, HunterCell.z(cell) + .5 - z) <= radius && loaded.test(cell)) seen.add(cell);
        }
    }

    boolean covers(List<Long> cells) {
        for (long cell : cells) if (!seen.contains(cell)) return false;
        return true;
    }
}
