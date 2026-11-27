package com.hunterbuddy.behavior.hunter.crossing.returns;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCheckPoint;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;

public final class HunterPushCrossing extends Action {
    private final HunterCheckContext check;

    public HunterPushCrossing(HunterCheckContext check) { super("push-crossing"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (!check.inPlace() && check.route().passageZones().crossingsStream().noneMatch(crossing -> crossing.id().equals(check.id()))) {
                check.route().passageZones().pushCrossing(new HunterCrossing(check.id(), check.originDimension(), check.targetDimension(),
                    HunterCheckPoint.at(check.portalState().sourcePortal().base()), check.journey().destination(), check.skipNode().id(),
                    check.portalState().placed().stream().map(HunterCheckPoint::at).toList(), 0, check.crossingOrigin()));
            }
            check.outcome().addFlag("SOURCE_FRAME_REMAINS");
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
