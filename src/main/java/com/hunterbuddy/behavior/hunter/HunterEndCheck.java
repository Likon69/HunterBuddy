package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.ExitReason;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import java.util.List;

public final class HunterEndCheck extends Action {
    private final HunterRoute route;

    public HunterEndCheck(HunterRoute route) {
        super("end-check");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterCheckContext check = route.check;
            route.passage.clear();
            check.releaseTool();
            check.placed.forEach(route.outputs.mining()::forgetTemporaryBlock);
            if (check.started() && !check.persisted) check.saveInterrupted(ExitReason.ABORTED);
            route.runtime.display().checkLines(List.of("Portal check=idle last=" + check.result + ": " + check.detail));
            route.check = null;
            route.noOldSince = -1;
            HunterDimension current = HunterDimension.from(route.world.identity().dimensionKey());
            if (current != route.dimension()) route.switchDimension(current);
            ctx.progress("hunter portal check finished=" + check.id);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
