package com.hunterbuddy.behavior.nodes.flight;

import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import java.util.Objects;

public final class NoteTakeoffFailure extends Decorator {
    private final FlightPlan plan;

    public NoteTakeoffFailure(FlightPlan plan, Node child) {
        super("note-takeoff-failure", child);
        this.plan = Objects.requireNonNull(plan);
    }

    @Override
    protected void onStart(TickContext ctx) { plan.attempts().clearTakeoffFailure(); }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        NodeResult result = child().execute(ctx);
        if (result instanceof Failure failure) plan.attempts().noteTakeoffFailure(failure.code());
        return result;
    }
}
