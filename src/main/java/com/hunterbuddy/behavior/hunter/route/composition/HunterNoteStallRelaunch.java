package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;

public final class HunterNoteStallRelaunch extends Action {
    private final HunterRoute route;

    public HunterNoteStallRelaunch(HunterRoute route) {
        super("note-stall-relaunch");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        HunterGrid grid = route.runtime().regions().grid();
        int stalled = route.pilot().stalledTicks();
        route.pilot().restartStall();
        ctx.transitions().progress();
        route.runtime().log("STALL_RELAUNCH branch=" + route.branch().branchLabel() + " stalledTicks=" + stalled + " courseEndOffsetChunks=" + route.branch().courseEndOffset()
            + " perceptionRevision=" + (grid == null ? "none" : grid.perceptionRevision()));
        return Success.INSTANCE;
    }
}
