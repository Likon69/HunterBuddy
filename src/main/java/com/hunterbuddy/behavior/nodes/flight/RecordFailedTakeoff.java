package com.hunterbuddy.behavior.nodes.flight;

import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import net.minecraft.util.math.BlockPos;

public final class RecordFailedTakeoff extends Decorator {
    private final FlightPlan plan;
    private BlockPos origin;

    public RecordFailedTakeoff(FlightPlan plan, Node child) {
        super("remember-failed-flight-launch", child);
        this.plan = plan;
    }

    @Override
    protected void onStart(TickContext ctx) {
        origin = plan.world().feet().toImmutable();
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        NodeResult result = child().execute(ctx);
        if (result instanceof Failure) plan.attempts().noteFailedTakeoff(origin);
        return result;
    }
}
