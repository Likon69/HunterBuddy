package com.hunterbuddy.behavior.hunter.trail.topology;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;

public final class HunterHubProximity {
    private static final double BLOCKS_PER_CHUNK = 16;

    public boolean near(HunterGrid grid, HunterNode node, int radiusChunks) {
        return grid.nodeIndex().query(node.chunkX() - radiusChunks, node.chunkZ() - radiusChunks, node.chunkX() + radiusChunks, node.chunkZ() + radiusChunks).stream()
            .anyMatch(hub -> hub.kind() == HunterNode.Kind.HUB && Math.hypot(hub.x() - node.x(), hub.z() - node.z()) <= radiusChunks * BLOCKS_PER_CHUNK);
    }
}
