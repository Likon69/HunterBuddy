package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class HunterNoteBudgetSpent extends Action {
    private final HunterRoute route;

    public HunterNoteBudgetSpent(HunterRoute route) {
        super("note-budget-spent");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (route.lineRun().lineActive()) return new Running("counting the run budget");
            if (route.player().present()) route.runState().budget().spend(route.player().x(), route.player().z(), System.currentTimeMillis());
            if (route.runState().end() == null) endIfExhausted();
            return new Running("counting the run budget");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private void endIfExhausted() {
        long now = System.currentTimeMillis();
        int maxKilometres = route.settings().integer(HunterSettings.BUDGET_KM);
        HunterBudget budget = route.runState().budget();
        if (!budget.exhausted(maxKilometres, route.settings().integer(HunterSettings.BUDGET_HOURS), now)) return;
        route.runState().finishRun(new HunterRouteEnd(HunterRouteEnd.Kind.BUDGET, "budget km=" + budget.kilometres() + " hours=" + budget.hours(now)));
    }
}
