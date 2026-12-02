package com.hunterbuddy.behavior.hunter.route.lead;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchState;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineDetour;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;

public final class HunterRefollowLead extends Action {
    private static final double BLOCKS_PER_CHUNK = 16.0;

    private final HunterRoute route;
    private long startedTick;

    public HunterRefollowLead(HunterRoute route) {
        super("lead-refollow");
        this.route = route;
    }

    public static boolean due(HunterRoute route) {
        HunterLineDetour detour = route.lineRun().detour();
        return detour.passageAtHome() && HunterLeadCrossFinished.of(route, detour.crossingId());
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        startedTick = route.runState().clockTick();
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        HunterLineDetour detour = route.lineRun().detour();
        long tick = route.runState().clockTick();
        HunterBranchState trail = detour.passages().trail();
        HunterSegment saved = trail.segment();
        long cell = HunterTrailResume.nearestCell(route, saved);
        if (route.navigation().distance(cell) > route.settings().integer("crossing-now-chunks") + route.navigation().vd()) return lost("trail-too-far");
        if (!regionReady(cell)) {
            if (tick - startedTick > route.settings().integer("acquire-seconds") * 20L) return lost("region-not-ready");
            return new Running("waiting for the trail region after the passage");
        }
        HunterSegment found = HunterTrailResume.find(route, saved, cell, trail.heading());
        if (found == null) return lost("trail-id-lost");
        route.branchControl().select(found, trail.heading());
        route.acquisition().markAcquired();
        route.runtime().log("LEAD_PASSAGE_REFOLLOW segment=" + found.id() + " saved=" + (found.id().equals(saved.id()) ? "same" : "renamed") + " heading=" + Math.round(Math.toDegrees(trail.heading())));
        route.lineRun().detour().trailResumed(tick);
        return Success.INSTANCE;
    }

    private boolean regionReady(long cell) {
        return route.runtime().regions().grid() != null
            && route.runtime().regions().regionReady(route.session().dimension(), HunterCell.x(cell) * BLOCKS_PER_CHUNK + BLOCKS_PER_CHUNK / 2, HunterCell.z(cell) * BLOCKS_PER_CHUNK + BLOCKS_PER_CHUNK / 2);
    }

    private NodeResult lost(String reason) {
        route.lineRun().detour().trailLost(reason);
        return Success.INSTANCE;
    }
}
