package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterMarkNoResources extends Action {
    private final HunterRoute route;

    public HunterMarkNoResources(HunterRoute route) {
        super("mark-no-resources");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            String reason = route.flightReserveReached() ? "flight reserve reached: " + route.flightFailure
                : route.noChestplate() ? "no chestplate" : "no free inventory slot";
            route.end = new HunterRouteEnd(HunterRouteEnd.Kind.NO_RESOURCES, reason);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
