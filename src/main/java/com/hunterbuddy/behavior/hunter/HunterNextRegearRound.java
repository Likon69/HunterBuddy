package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterNextRegearRound extends Action {
    private final HunterRoute route;

    public HunterNextRegearRound(HunterRoute route) {
        super("next-regear-round");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterRegear regear = route.regear;
            regear.rounds++;
            if (regear.roundKind == HunterSupplyKind.ROCKETS) regear.rocketRounds++;
            regear.roundKind = null;
            regear.shulker = null;
            regear.suppliesTaken = false;
            regear.stored = false;
            regear.save(ctx, "next-round");
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
