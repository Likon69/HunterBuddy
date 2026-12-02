package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.List;

public final class HunterSeenPortalsAhead {
    private HunterSeenPortalsAhead() {}

    public static List<HunterNode> of(HunterSkipMemory memory, HunterNavigation navigation, HunterDimension dimension, double chunks) {
        return memory.skipsStream()
            .filter(node -> node.dimension() == dimension && node.square() == HunterNode.Square.SEEN_PORTAL && node.skip() == null)
            .filter(memory::usableSeenNode)
            .filter(memory::ahead)
            .filter(node -> navigation.distance(HunterCell.key(node.chunkX(), node.chunkZ())) <= chunks)
            .toList();
    }
}
