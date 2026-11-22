package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.Collection;
import java.util.stream.Stream;

public final class HunterSeenPortalRevival {
    private HunterSeenPortalRevival() {}

    public static int clear(Collection<HunterNode> retained, Stream<HunterGrid> grids) {
        int count = clearFailed(retained);
        for (HunterGrid grid : grids.toList()) {
            for (HunterNode node : grid.nodes().values()) {
                if (!failedSeenPortal(node)) continue;
                node.noteSkip(null);
                grid.touch(node.chunkX(), node.chunkZ());
                count++;
            }
        }
        return count;
    }

    private static int clearFailed(Collection<HunterNode> nodes) {
        int count = 0;
        for (HunterNode node : nodes) {
            if (!failedSeenPortal(node)) continue;
            node.noteSkip(null);
            count++;
        }
        return count;
    }

    private static boolean failedSeenPortal(HunterNode node) {
        return node.square() == HunterNode.Square.SEEN_PORTAL && node.skip() == HunterNode.Skip.FAILED;
    }
}
