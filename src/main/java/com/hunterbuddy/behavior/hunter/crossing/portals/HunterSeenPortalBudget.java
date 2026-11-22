package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;

public final class HunterSeenPortalBudget {
    private HunterSeenPortalBudget() {}

    public static int ticks(HunterCheckContext check, int bounded) {
        HunterNode node = check.skipNode();
        return node != null && node.square() == HunterNode.Square.SEEN_PORTAL ? Integer.MAX_VALUE : bounded;
    }
}
