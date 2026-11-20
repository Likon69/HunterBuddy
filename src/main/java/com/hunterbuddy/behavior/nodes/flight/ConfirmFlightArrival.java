package com.hunterbuddy.behavior.nodes.flight;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.mc.flight.FlightTerrain;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;

public final class ConfirmFlightArrival extends Action {
    private final FlightPlan plan;
    private final Predicate<BlockPos> landing;
    private int stable;

    public ConfirmFlightArrival(FlightPlan plan) {
        this(plan, point -> FlightTerrain.landing(point, plan.world()));
    }

    public ConfirmFlightArrival(FlightPlan plan, Predicate<BlockPos> landing) {
        super("confirm-dry-flight-arrival");
        this.plan = plan;
        this.landing = landing;
        limit(100);
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        stable = 0;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        if (ctx.sensors().gliding() || !ctx.sensors().onGround() && !ctx.sensors().inWater()) {
            stable = 0;
            return new Running("waiting for grounded landing evidence");
        }
        if (ctx.sensors().inWater() || plan.course().landing() == null || plan.distance(plan.course().landing()) > 12
            || !landing.test(plan.world().feet())) {
            return fail(FailureCode.UNREACHABLE, "landing missed the selected dry flat point; choose the next candidate");
        }
        if (!ctx.monitor().samplesValid(ctx.tick())) stable = 0;
        else stable++;
        if (stable < 10) return new Running("confirming stable dry arrival");
        ctx.checkpoint(ctx.owner());
        return Success.INSTANCE;
    }

    @Override
    protected void onResume(TickContext ctx, long ticks, long ms) {
        stable = 0;
    }
}
