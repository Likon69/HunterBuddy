package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import java.util.List;

public final class HunterConfirmSupplies extends Action {
    private final HunterRoute route;

    public HunterConfirmSupplies(HunterRoute route) {
        super("confirm-supplies");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterRegear regear = route.regear;
            List<String> missing = regear.needs.unmet().stream().filter(need -> need.kind() != HunterSupplyKind.OBSIDIAN)
                .map(need -> need.kind().label).toList();
            if (!missing.isEmpty()) {
                regear.shortage = "supplies missing: " + String.join(", ", missing);
                route.runtime.log("REGEAR_SUPPLIES_MISSING " + missing);
                regear.save(ctx, "supplies-missing");
                return Success.INSTANCE;
            }
            regear.suppliesTaken = true;
            route.runtime.log("REGEAR_SUPPLIES_TAKEN");
            regear.save(ctx, "supplies-taken");
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
