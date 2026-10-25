package com.hunterbuddy.behavior.nodes;

import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.RocketAction;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.mc.BaritoneBridge;
import com.hunterbuddy.behavior.resource.ElytraTakeoff;
import com.hunterbuddy.behavior.resource.Outputs;
import net.minecraft.util.math.BlockPos;

public final class BaritoneElytraTo extends RocketAction {
    private static final double ARRIVAL_RANGE = 48;
    private static final double TAKEOFF_FAIL_RADIUS = 16;
    private static final int TAKEOFF_WAIT_TICKS = 20;
    private final Runnable airborne;
    private double startX;
    private double startZ;
    private boolean takeoffReported;
    private final Key<BlockPos> destination;
    private final BaritoneBridge bridge;
    private final Outputs outputs;
    private int waiting;
    private boolean flew;

    public BaritoneElytraTo(Key<BlockPos> destination, BaritoneBridge bridge, Outputs outputs) {
        this(destination, bridge, outputs, () -> {});
    }

    public BaritoneElytraTo(Key<BlockPos> destination, BaritoneBridge bridge, Outputs outputs, Runnable airborne) {
        super("baritone-elytra"); this.destination = destination; this.bridge = bridge; this.outputs = outputs; this.airborne = airborne;
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        waiting = 0;
        flew = false;
        takeoffReported = false;
        startX = ctx.sensors().x();
        startZ = ctx.sensors().z();
    }
    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        BlockPos pos = ctx.bb().get(ctx.owner(), destination).orElse(null);
        if (pos == null) return fail(FailureCode.NO_OPTION, "elytra destination missing");
        if (!bridge.elytraAvailable()) return fail(FailureCode.UNSUPPORTED, "Baritone elytra is supported only in the Nether");
        if (!ctx.sensors().gliding() && Math.hypot(ctx.sensors().x() - pos.getX(), ctx.sensors().z() - pos.getZ()) <= 3) return Success.INSTANCE;
        if (flew && !ctx.sensors().gliding() && (ctx.sensors().onGround() || ctx.sensors().inWater() || ctx.sensors().submerged())) {
            double away = Math.hypot(ctx.sensors().x() - pos.getX(), ctx.sensors().z() - pos.getZ());
            if (away <= ARRIVAL_RANGE) return Success.INSTANCE;
            if (ctx.sensors().onGround() && nearStart(ctx)) return fail(FailureCode.TAKEOFF_FAILED, "elytra takeoff failed near its starting position");
            return fail(FailureCode.UNREACHABLE, "elytra landed " + Math.round(away) + " blocks from the destination " + pos.toShortString() + ", limit " + Math.round(ARRIVAL_RANGE));
        }
        String refusal = outputs.elytra(ctx.owner(), pos, true, ElytraTakeoff.BARITONE);
        if (refusal != null) return fail(FailureCode.REFUSED, refusal);
        if (ctx.sensors().gliding() && outputs.ownElytra()) flew = true;
        if (flew && !nearStart(ctx) && !takeoffReported) {
            takeoffReported = true;
            airborne.run();
        }
        if (++waiting > TAKEOFF_WAIT_TICKS && !outputs.ownElytra()) return fail(ctx.sensors().onGround() && !ctx.sensors().gliding() && nearStart(ctx) ? FailureCode.TAKEOFF_FAILED : FailureCode.UNREACHABLE, "elytra process ended before arrival");
        return new Running("Baritone elytra destination=" + pos);
    }

    private boolean nearStart(TickContext ctx) {
        return Math.hypot(ctx.sensors().x() - startX, ctx.sensors().z() - startZ) < TAKEOFF_FAIL_RADIUS;
    }
}
