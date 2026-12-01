package com.hunterbuddy.behavior.hunter.route.relocation;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import java.util.Objects;
import net.minecraft.util.math.BlockPos;

final class HunterPlanRelocation extends Action {
    private final HunterRoute route;
    private final String reason;

    HunterPlanRelocation(HunterRoute route, String reason) {
        super("plan-order-relocation");
        this.route = route;
        this.reason = reason;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterRelocation relocation = route.regear().relocation();
            BlockPos to = relocation.plan(route.world().feet(), ctx.sensors().yaw(), route.world().topY(), HunterUserOrder.target(route));
            route.runtime().log("ORDER_RELOCATE attempt=" + relocation.attempt() + " to=" + to.getX() + "," + to.getZ() + " y=" + to.getY() + " reason=" + reason);
            route.regear().restartAfterRelocation();
            route.pilot().orderRelocated();
            return Success.INSTANCE;
        } catch (RuntimeException ex) { return fail(FailureCode.REFUSED, Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
