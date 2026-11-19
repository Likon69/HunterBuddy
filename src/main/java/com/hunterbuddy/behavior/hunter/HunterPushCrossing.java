package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterPushCrossing extends Action {
    private final HunterCheckContext check;

    public HunterPushCrossing(HunterCheckContext check) { super("push-crossing"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (!check.inPlace() && check.route.crossings.stream().noneMatch(crossing -> crossing.id().equals(check.id))) {
                check.route.crossings.add(new HunterCrossing(check.id, check.originDimension, check.targetDimension,
                    HunterCheckPoint.at(check.sourcePortal.base()), check.destination, check.skipNode.id,
                    check.placed.stream().map(HunterCheckPoint::at).toList(), 0));
            }
            check.flags.add("SOURCE_FRAME_REMAINS");
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
