package com.hunterbuddy.behavior.nodes.flight;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.runtime.RocketAction;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.navigation.BaritoneBridge;
import com.hunterbuddy.behavior.resource.ElytraTakeoff;
import com.hunterbuddy.behavior.resource.Outputs;
import net.minecraft.util.math.BlockPos;

abstract class BaritoneElytraAction extends RocketAction {
    private static final int TAKEOFF_FAIL_RADIUS = 16;
    private static final int TAKEOFF_WAIT_TICKS = 20;
    private final Runnable airborne;
    private final Key<BlockPos> destination;
    private final BaritoneBridge bridge;
    private final Outputs outputs;
    private double startX;
    private double startZ;
    private boolean takeoffReported;
    private int waiting;
    private boolean flew;
    protected BlockPos lastCommanded;

    BaritoneElytraAction(String name, Key<BlockPos> destination, BaritoneBridge bridge, Outputs outputs, Runnable airborne) {
        super(name);
        this.destination = destination;
        this.bridge = bridge;
        this.outputs = outputs;
        this.airborne = airborne;
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        waiting = 0;
        flew = false;
        takeoffReported = false;
        lastCommanded = null;
        startX = ctx.sensors().x();
        startZ = ctx.sensors().z();
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            BlockPos pos = ctx.bb().get(ctx.owner(), destination).orElse(null);
            if (pos == null) return fail(FailureCode.NO_OPTION, "elytra destination missing");
            NodeResult completed = beforeCommand(ctx, pos);
            if (completed != null) return completed;
            if (!bridge.elytraAvailable()) return fail(FailureCode.UNSUPPORTED, "Baritone elytra is supported only in the Nether and the Overworld");
            String refusal = outputs.elytra(ctx.owner(), pos, true, ElytraTakeoff.BARITONE);
            if (refusal != null) return fail(FailureCode.REFUSED, refusal);
            lastCommanded = pos.toImmutable();
            if (ctx.sensors().gliding() && outputs.ownElytra()) flew = true;
            if (flew && !nearStart(ctx) && !takeoffReported) {
                takeoffReported = true;
                airborne.run();
            }
            if (++waiting > TAKEOFF_WAIT_TICKS && !outputs.ownElytra() && !landing(ctx))
                return fail(!flew && !ctx.sensors().gliding() && nearStart(ctx)
                    ? FailureCode.TAKEOFF_FAILED : FailureCode.UNREACHABLE, "elytra process ended before arrival");
            return afterCommand(ctx, pos);
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    protected abstract NodeResult afterCommand(TickContext ctx, BlockPos destination);

    protected NodeResult beforeCommand(TickContext ctx, BlockPos destination) { return null; }

    private boolean landing(TickContext ctx) { return flew && !ctx.sensors().gliding(); }

    protected boolean nearStart(TickContext ctx) {
        return Math.hypot(ctx.sensors().x() - startX, ctx.sensors().z() - startZ) < TAKEOFF_FAIL_RADIUS;
    }

    protected boolean flew() { return flew; }
}
