package com.hunterbuddy.behavior.hunter.crossing.returns;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

final class HunterRetryInPlace extends Action {
    private final HunterCheckContext check;

    HunterRetryInPlace(HunterCheckContext check) {
        super("retry-return-in-place");
        this.check = check;
    }

    static boolean due(HunterCheckContext check) {
        HunterRoute route = check.route();
        HunterCrossing crossing = check.returnCrossing();
        if (route.acquisition().noTraceReturnPending() || check.inPlace() || crossing == null || check.inDestination() || route.session().dimension() != crossing.to()
            || !crossing.returnsToOverworldFromNether() || !HunterReturnPlan.transferSettled(route, crossing.to())
            || !HunterReturnPlacement.groundRetryAllowed(route.crossingRun().crossingHold().groundRetried(crossing.id()), crossing.returnsExhausted())) return false;
        HunterReturnPlan.Decision decision = HunterReturnPlan.decide(route, new HunterReturnPlan.Spot(route.session().dimension(), route.player().x(), route.player().z()), HunterReturnPlan.target(crossing));
        return decision.way() == HunterReturnPlacement.Way.IN_PLACE;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        HunterRoute route = check.route();
        HunterCrossing crossing = check.returnCrossing();
        route.crossingRun().crossingHold().noteGroundRetried(crossing.id());
        route.runtime().log("RETURN_RETRY_IN_PLACE crossing=" + crossing.id() + " reason=arrival-beyond-limit");
        route.crossingRun().selectSkip(null);
        return Success.INSTANCE;
    }
}
