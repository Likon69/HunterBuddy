package com.hunterbuddy.behavior.nodes;

import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.mc.BaritoneBridge;
import com.hunterbuddy.behavior.resource.Outputs;
import net.minecraft.util.math.BlockPos;

public final class BaritoneElytraTo extends BaritoneElytraAction {
    private static final double ARRIVAL_RANGE = 48;

    public BaritoneElytraTo(Key<BlockPos> destination, BaritoneBridge bridge, Outputs outputs) {
        this(destination, bridge, outputs, () -> {});
    }

    public BaritoneElytraTo(Key<BlockPos> destination, BaritoneBridge bridge, Outputs outputs, Runnable airborne) {
        super("baritone-elytra", destination, bridge, outputs, airborne);
    }

    @Override
    protected NodeResult beforeCommand(TickContext ctx, BlockPos pos) {
        if (!ctx.sensors().gliding() && !flew() && Math.hypot(ctx.sensors().x() - pos.getX(), ctx.sensors().z() - pos.getZ()) <= 3)
            return Success.INSTANCE;
        if (flew() && !ctx.sensors().gliding() && (ctx.sensors().onGround() || ctx.sensors().inWater() || ctx.sensors().submerged())) {
            double away = Math.hypot(ctx.sensors().x() - pos.getX(), ctx.sensors().z() - pos.getZ());
            if (away <= ARRIVAL_RANGE) return Success.INSTANCE;
            if (ctx.sensors().onGround() && nearStart(ctx)) return fail(FailureCode.TAKEOFF_FAILED, "elytra takeoff failed near its starting position");
            return fail(FailureCode.UNREACHABLE, "elytra landed " + Math.round(away) + " blocks from the destination " + pos.toShortString() + ", limit " + Math.round(ARRIVAL_RANGE));
        }
        return null;
    }

    @Override
    protected NodeResult afterCommand(TickContext ctx, BlockPos pos) { return new Running("Baritone elytra destination=" + pos); }
}
