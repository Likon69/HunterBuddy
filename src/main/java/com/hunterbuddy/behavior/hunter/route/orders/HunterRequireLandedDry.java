package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.regear.site.HunterRegearBox;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import net.minecraft.util.math.BlockPos;

public final class HunterRequireLandedDry extends Action {
    private final HunterRoute route;

    public HunterRequireLandedDry(HunterRoute route) {
        super("require-landed-dry");
        this.route = route;
    }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        Sensors sensors = ctx.sensors();
        String reason = sensors.gliding() ? "gliding" : sensors.inLava() ? "in lava" : !sensors.onGround() ? "not on the ground" : !solidDryFloor() ? "no solid dry floor" : null;
        if (reason != null) {
            route.runtime().log("LAND_ORDER state=retry reason=" + reason);
            return fail(FailureCode.NO_OPTION, "land order not finished: " + reason);
        }
        route.runtime().log("LAND_ORDER state=landed");
        return Success.INSTANCE;
    }

    private boolean solidDryFloor() {
        BlockPos feet = route.world().feet();
        return HunterRegearBox.floorFilled(route.world(), feet.down()) && route.world().state(feet.down()).getFluidState().isEmpty();
    }
}
