package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;

public final class HunterConfirmArrival extends Action {
    private final HunterCheckContext check;
    private final HunterDimension target;

    public HunterConfirmArrival(HunterCheckContext check, HunterDimension target) {
        super("confirm-arrival(" + target + ")"); this.check = check; this.target = target;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            var route = check.route();
            if (HunterDimension.from(route.world().identity().dimensionKey()) != target) return fail(FailureCode.NOT_CONFIRMED, "portal passage reached unexpected dimension");
            if (target == check.originDimension() && HunterCheckPoint.at(route.world().feet()).chebyshev(check.journey().nether()) > 16) {
                return fail(FailureCode.UNREACHABLE, "FAILED_RETURN: portal returned more than 16 Nether blocks from source");
            }
            if (target == check.targetDimension()) check.journey().confirmDestinationArrival();
            else check.journey().confirmReturned();
            route.passage().clear();
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
