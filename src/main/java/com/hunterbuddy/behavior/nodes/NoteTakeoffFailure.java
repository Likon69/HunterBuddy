package com.hunterbuddy.behavior.nodes;

import com.hunterbuddy.behavior.core.Decorator;
import com.hunterbuddy.behavior.core.Failure;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.mc.FlightPlan;
import java.util.Objects;

public final class NoteTakeoffFailure extends Decorator {
    private final FlightPlan plan;

    public NoteTakeoffFailure(FlightPlan plan, Node child) {
        super("note-takeoff-failure", child);
        this.plan = Objects.requireNonNull(plan);
    }

    @Override
    protected void onStart(TickContext ctx) { plan.takeoffFailure = null; }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        NodeResult result = child().execute(ctx);
        if (result instanceof Failure failure) plan.takeoffFailure = failure.code();
        return result;
    }
}
