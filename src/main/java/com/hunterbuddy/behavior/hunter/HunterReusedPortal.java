package com.hunterbuddy.behavior.hunter;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

final class HunterReusedPortal {
    private HunterPortal portal;
    private HunterPortal retry;
    private HunterPortalShape shape;
    private BlockPos stand;
    private Direction normal;
    private long approachTick;

    HunterPortal portal() { return portal; }
    HunterPortalShape shape() { return shape; }
    BlockPos stand() { return stand; }
    Direction normal() { return normal; }
    boolean present() { return portal != null; }
    boolean unread() { return portal != null && shape == null; }
    long approachTicks(long tick) { return tick - approachTick; }
    void startApproach(long tick) { approachTick = tick; }

    void resumeRetry() {
        portal = retry;
        retry = null;
    }

    void reuse(HunterPortal seen) { portal = seen; }

    void lose() { portal = null; shape = null; stand = null; normal = null; retry = null; }

    void read(HunterPortalShape readShape, BlockPos standCell, Direction facing) {
        shape = readShape;
        stand = standCell;
        normal = facing;
    }

    void carryToNextAttempt() {
        if (portal != null) retry = portal;
        portal = null;
        shape = null;
        stand = null;
        normal = null;
    }
}
