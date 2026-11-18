package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;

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
            if (route.lineActive()) return new Running("counting the run budget");
            if (route.player.present()) route.budget.spend(route.player.x(), route.player.z(), System.currentTimeMillis());
            if (route.end == null) endIfExhausted();
            return new Running("counting the run budget");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private void endIfExhausted() {
        long now = System.currentTimeMillis();
        int maxKilometres = route.settings.integer(HunterSettings.BUDGET_KM);
        if (!route.budget.exhausted(maxKilometres, route.settings.integer(HunterSettings.BUDGET_HOURS), now)) return;
        route.end = new HunterRouteEnd(HunterRouteEnd.Kind.BUDGET, "budget km=" + route.budget.kilometres() + " hours=" + route.budget.hours(now));
    }
}
