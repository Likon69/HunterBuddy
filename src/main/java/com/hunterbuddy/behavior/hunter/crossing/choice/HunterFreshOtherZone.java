package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;

public final class HunterFreshOtherZone {
    private static final int RADIUS_CHUNKS = 8;

    private HunterFreshOtherZone() {}

    public static boolean near(HunterGrid grid, HunterNode node, long now, long maxAgeMs) {
        for (int dx = -RADIUS_CHUNKS; dx <= RADIUS_CHUNKS; dx++) for (int dz = -RADIUS_CHUNKS; dz <= RADIUS_CHUNKS; dz++) {
            if (Math.hypot(dx, dz) > RADIUS_CHUNKS) continue;
            HunterCell cell = grid.cell(node.chunkX() + dx, node.chunkZ() + dz);
            if (cell != null && cell.era() == ChunkEra.MODERN_FRESH_OTHER && now - cell.seenAt() <= maxAgeMs) return true;
        }
        return false;
    }
}
