package com.hunterbuddy.behavior.hunter.route.lead;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterLeadCandidate;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCheckPoint;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchState;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineDetour;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;

public final class HunterLeadCross extends Action {
    private final HunterRoute route;

    public HunterLeadCross(HunterRoute route) {
        super("lead-cross");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        HunterLineDetour detour = route.lineRun().detour();
        if (!HunterLeadCrossGuard.due(route)) return Success.INSTANCE;
        HunterNode node = chosen(detour);
        if (node == null) return Success.INSTANCE;
        boolean atTheTrailEnd = detour.trailEnd() != null;
        HunterBranchState trail = atTheTrailEnd ? null : route.branch().branchState(false);
        route.branchControl().clearBranch();
        route.acquisition().deferAcquisition();
        HunterCheckContext check = new HunterCheckContext(route, node, new HunterCheckPoint(node.x(), route.player().feet().getY(), node.z()));
        route.crossingRun().selectSkip(check);
        if (atTheTrailEnd) detour.attempt(node.id());
        else detour.beginPassage(node, trail);
        detour.beginCrossing(check.id());
        route.runtime().log("LEAD_CROSS_BEGIN node=" + node.id() + " crossing=" + check.id());
        return Success.INSTANCE;
    }

    private HunterNode chosen(HunterLineDetour detour) {
        HunterLeadCandidate candidate = HunterLeadCandidate.of(route);
        if (detour.trailEnd() != null) return candidate.decide(detour.trailEnd()).node();
        HunterNode offered = detour.offeredPassage();
        String stale = offered == null ? null : HunterPassageLink.stale(route, offered);
        if (offered != null && stale == null) return offered;
        if (offered != null) route.runtime().log("LEAD_PASSAGE_CANDIDATE node=" + offered.id() + " stale=" + stale);
        detour.offerPassage(null, null);
        return null;
    }
}
