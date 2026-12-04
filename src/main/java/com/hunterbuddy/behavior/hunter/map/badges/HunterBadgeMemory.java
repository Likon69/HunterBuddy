package com.hunterbuddy.behavior.hunter.map.badges;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasScene;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class HunterBadgeMemory {
    static final int ROUNDING = 1;

    record Offset(int dx, int dz) {}

    private Map<HunterAtlasData.Mark, Offset> offsets = Map.of();

    List<Offset> candidates(HunterAtlasScene.Group group) {
        Offset kept = offsets.get(group.marks().getFirst());
        if (kept == null) return List.of();
        List<Offset> out = new ArrayList<>();
        out.add(kept);
        for (int dz = -ROUNDING; dz <= ROUNDING; dz++) for (int dx = -ROUNDING; dx <= ROUNDING; dx++)
            if (dx != 0 || dz != 0) out.add(new Offset(kept.dx() + dx, kept.dz() + dz));
        return out;
    }

    void keep(List<HunterAtlasBadge> placed) {
        Map<HunterAtlasData.Mark, Offset> next = new HashMap<>();
        for (HunterAtlasBadge badge : placed) {
            if (badge.kind() != HunterAtlasBadge.Kind.BADGE) continue;
            int width = badge.box().right() - badge.box().left(), height = badge.box().bottom() - badge.box().top();
            int dx = badge.box().left() - ((int) Math.round(badge.anchor().x()) - width / 2);
            int dz = badge.box().top() - ((int) Math.round(badge.anchor().z()) - height / 2);
            next.put(badge.group().marks().getFirst(), new Offset(dx, dz));
        }
        offsets = Map.copyOf(next);
    }
}
