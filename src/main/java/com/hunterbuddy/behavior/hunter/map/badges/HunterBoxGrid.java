package com.hunterbuddy.behavior.hunter.map.badges;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterScreenBox;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class HunterBoxGrid {
    private static final int CELL = 32;
    private final Map<Long, List<HunterScreenBox>> cells = new HashMap<>();

    void add(HunterScreenBox box) {
        for (int x = Math.floorDiv(box.left(), CELL); x <= Math.floorDiv(box.right(), CELL); x++)
            for (int z = Math.floorDiv(box.top(), CELL); z <= Math.floorDiv(box.bottom(), CELL); z++) cells.computeIfAbsent(key(x, z), ignored -> new ArrayList<>()).add(box);
    }

    void remove(HunterScreenBox box) {
        for (int x = Math.floorDiv(box.left(), CELL); x <= Math.floorDiv(box.right(), CELL); x++)
            for (int z = Math.floorDiv(box.top(), CELL); z <= Math.floorDiv(box.bottom(), CELL); z++) {
                List<HunterScreenBox> list = cells.get(key(x, z));
                if (list != null) list.remove(box);
            }
    }

    boolean touches(HunterScreenBox box, int margin) {
        for (int x = Math.floorDiv(box.left() - margin, CELL); x <= Math.floorDiv(box.right() + margin, CELL); x++)
            for (int z = Math.floorDiv(box.top() - margin, CELL); z <= Math.floorDiv(box.bottom() + margin, CELL); z++) {
                List<HunterScreenBox> list = cells.get(key(x, z));
                if (list != null) for (HunterScreenBox other : list) if (other.touches(box, margin)) return true;
            }
        return false;
    }

    Set<HunterScreenBox> touching(HunterScreenBox box, int margin) {
        Set<HunterScreenBox> found = new LinkedHashSet<>();
        for (int x = Math.floorDiv(box.left() - margin, CELL); x <= Math.floorDiv(box.right() + margin, CELL); x++)
            for (int z = Math.floorDiv(box.top() - margin, CELL); z <= Math.floorDiv(box.bottom() + margin, CELL); z++) {
                List<HunterScreenBox> list = cells.get(key(x, z));
                if (list == null) continue;
                for (HunterScreenBox other : list) if (other.touches(box, margin)) found.add(other);
            }
        return found;
    }

    private static long key(int x, int z) { return ((long) x << 32) ^ (z & 0xffffffffL); }
}
