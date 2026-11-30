package com.hunterbuddy.behavior.hunter.search;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterChooseNearestBranch extends Action {
    private final HunterRoute route;

    public HunterChooseNearestBranch(HunterRoute route) {
        super("choose-nearest-known-branch");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterSearchTarget branch = route.search().request().reason() == HunterSearchRequest.Reason.CROSSING_ARRIVAL ? HunterNearestBranch.find(route, ctx.sensors().feetY()) : null;
            if (branch == null) return fail(FailureCode.NO_OPTION, "no known branch is near");
            route.search().choose(branch, branch.distance(route.player().x(), route.player().z()), "nearest-known-branch");
            return Success.INSTANCE;
        } catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
