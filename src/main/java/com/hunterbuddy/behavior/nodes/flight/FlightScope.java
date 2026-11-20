package com.hunterbuddy.behavior.nodes.flight;

import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.flight.FlightBiomes;
import com.hunterbuddy.behavior.mc.flight.FlightMeasurement;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;

public final class FlightScope extends Decorator {
    private final FlightPlan plan;
    private final boolean measured;
    private FlightMeasurement measurement;
    private FlightBiomes biomes;
    private boolean initialized;

    public FlightScope(FlightPlan plan, Node child) {
        this(plan, child, true);
    }

    private FlightScope(FlightPlan plan, Node child, boolean measured) {
        super(measured ? "measured-flight" : "unmeasured-flight", child);
        this.plan = plan;
        this.measured = measured;
    }

    public static FlightScope unmeasured(FlightPlan plan, Node child) {
        return new FlightScope(plan, child, false);
    }

    @Override
    protected void onStart(TickContext ctx) {
        initialized = false;
        String owner = ctx.owner();
        if (!plan.pilot().pilotClaimHeld()) activation().defer(() -> plan.outputs().flight().releasePilot(owner));
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        try {
            if (!initialized) {
                plan.initialize(ctx);
                claimOrVerify(ctx);
                plan.outputs().inventory().observePlayer();
                if (measured) {
                    measurement = new FlightMeasurement(plan);
                    measurement.reset(ctx);
                    biomes = new FlightBiomes(plan.world(), plan.outputs().flight().knowledge(ctx), ctx);
                }
                initialized = true;
            }
            if (!plan.course().worldKey().equals(plan.world().storageKey())) {
                return fail(FailureCode.REFUSED, "flight belongs to another world or dimension");
            }
            if (measured) {
                measurement.sample(ctx);
                biomes.sample(ctx);
            }
            plan.pilot().observe(ctx);
            if (!plan.course().returning() && ctx.sensors().gliding() && plan.totalDurability() <= plan.returnWear() + 16) {
                String reason = "untouchable return elytra durability reserve reached";
                rememberFailure(ctx, reason);
                return fail(FailureCode.BUDGET, reason);
            }
            NodeResult result = child().execute(ctx);
            if (result instanceof Failure failure) rememberFailure(ctx, failure.reason());
            return result;
        } catch (OperationFailure ex) {
            rememberFailure(ctx, ex.getMessage());
            return fail(ex.code(), ex.getMessage());
        } catch (IllegalStateException ex) {
            rememberFailure(ctx, ex.getMessage());
            return fail(FailureCode.FAULT, ex.getMessage());
        }
    }

    private void claimOrVerify(TickContext ctx) {
        if (!plan.pilot().pilotClaimHeld()) {
            plan.outputs().flight().claim(ctx.owner(), plan::rocketReserve);
            return;
        }
        if (!plan.outputs().flight().ownsPilot(ctx.owner())) throw new IllegalStateException("the pilot flight claim is not held by " + ctx.owner());
    }

    private void rememberFailure(TickContext ctx, String reason) {
        ctx.bb().set(ctx.owner(), FlightPlan.LAST_FAILURE, reason);
        ctx.checkpoint(ctx.owner());
    }

    @Override
    protected void onResume(TickContext ctx, long ticks, long ms) {
        if (measured && initialized && plan.world().available()) measurement.reset(ctx);
        if (initialized && !plan.pilot().pilotClaimHeld() && !plan.outputs().flight().ownsPilot(ctx.owner())) {
            plan.outputs().flight().claim(ctx.owner(), plan::rocketReserve);
        }
        plan.course().resumeAfter(ticks);
    }

    @Override
    protected void onStop(TickContext ctx, ExitReason reason) {
        if (measured && initialized && plan.world().available() && plan.course().worldKey().equals(plan.world().storageKey())) {
            measurement.sample(ctx);
            plan.performance().save(ctx);
            biomes.save(ctx);
        }
    }
}
