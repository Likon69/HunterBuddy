package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterLoadDestination extends Action {
    private final HunterCheckContext check;

    public HunterLoadDestination(HunterCheckContext check) {
        super("load-destination");
        this.check = check;
        limit(check.route.settings.integer("portal-stage-seconds") * 20);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            var route = check.route;
            if (!route.world.available() || route.runtime.world().dimension() != HunterDimension.OVERWORLD || !route.world.loadedRadiusOne()) {
                return new Running("waiting for destination world and surrounding chunks");
            }
            if (!route.runtime.regions().loadAt(route.x(), route.z())) return new Running("waiting for destination regional memory");
            HunterCell cell = route.runtime.regions().grid().cell(route.x(), route.z());
            if (cell == null || cell.seenAt() < check.departedAt || System.currentTimeMillis() - check.arrivedAt < 500) {
                return new Running("waiting for received destination chunk classification");
            }
            check.destinationLoaded = true;
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
