package com.hunterbuddy.behavior.hunter.perception.found;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterHighways;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;

public final class HunterFoundDistances {
    static final long NONE = -1L;
    private static final int HUB_WINDOW_CHUNKS = 32;
    private static final double BLOCKS_PER_CHUNK = 16;
    private final HunterHighways highways = new HunterHighways();

    public long highway(HunterDimension dimension, double x, double z) { return Math.round(highways.distance(dimension, x, z)); }

    public long hub(HunterGrid grid, double x, double z) {
        if (grid == null) return NONE;
        int chunkX = (int) Math.floor(x / BLOCKS_PER_CHUNK);
        int chunkZ = (int) Math.floor(z / BLOCKS_PER_CHUNK);
        double nearest = Double.MAX_VALUE;
        for (HunterNode node : grid.nodeIndex().query(chunkX - HUB_WINDOW_CHUNKS, chunkZ - HUB_WINDOW_CHUNKS, chunkX + HUB_WINDOW_CHUNKS, chunkZ + HUB_WINDOW_CHUNKS)) {
            if (node.kind() == HunterNode.Kind.HUB) nearest = Math.min(nearest, Math.hypot(node.x() - x, node.z() - z));
        }
        return nearest == Double.MAX_VALUE ? NONE : Math.round(nearest);
    }
}
