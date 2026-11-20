package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;

public final class HunterNoteCrossingCost extends Action {
    private final HunterCheckContext check;

    public HunterNoteCrossingCost(HunterCheckContext check) { super("note-crossing-cost"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (check.returning()) return Success.INSTANCE;
            long duration = System.currentTimeMillis() - check.startedAt();
            check.route().crossingLearning().knowledge().cost().measured(duration);
            check.route().runtime().log("CROSSING_COST check=" + check.id() + " ms=" + duration + " median_seconds=" + check.route().crossingLearning().knowledge().cost().seconds());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
