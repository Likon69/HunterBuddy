package com.hunterbuddy.behavior.hunter.crossing.portals;

import java.util.function.Consumer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public final class HunterReusedPortal {
    private HunterPortal portal;
    private HunterPortal retry;
    private HunterPortalShape shape;
    private BlockPos stand;
    private Direction normal;
    private long approachTick;
    private boolean inside;
    private long insideSince;

    public HunterPortal portal() { return portal; }
    public HunterPortalShape shape() { return shape; }
    public BlockPos stand() { return stand; }
    public Direction normal() { return normal; }
    public boolean present() { return portal != null; }
    public boolean unread() { return portal != null && shape == null; }
    public long approachTicks(long tick) { return tick - approachTick; }
    void startApproach(long tick) { approachTick = tick; }

    public void resumeRetry() {
        portal = retry;
        retry = null;
    }

    public void reuse(HunterPortal seen) { portal = seen; }

    void lose() { portal = null; shape = null; stand = null; normal = null; retry = null; inside = false; }

    void read(HunterPortalShape readShape, BlockPos standCell, Direction facing) {
        shape = readShape;
        stand = standCell;
        normal = facing;
    }

    public void carryToNextAttempt() {
        if (portal != null) retry = portal;
        portal = null;
        shape = null;
        stand = null;
        normal = null;
        inside = false;
    }

    public void observe(boolean insideNow, long tick, String checkId, Consumer<String> log) {
        if (insideNow == inside) return;
        inside = insideNow;
        if (insideNow) {
            insideSince = tick;
            log.accept("PORTAL_OPENING_ENTERED check=" + checkId);
        } else log.accept("PORTAL_OPENING_LEFT check=" + checkId + " ticks=" + (tick - insideSince));
    }

    public void leave(long tick, String checkId, Consumer<String> log) { observe(false, tick, checkId, log); }
}
