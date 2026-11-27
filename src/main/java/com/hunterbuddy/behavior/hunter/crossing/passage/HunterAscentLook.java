package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.runtime.Conditions;
import com.hunterbuddy.behavior.resource.LookIntent;
import com.hunterbuddy.behavior.resource.Outputs;
import java.util.function.DoubleSupplier;
import java.util.function.ToDoubleFunction;

final class HunterAscentLook extends Action {
    static final float STRAIGHT_UP_DEGREES = -90f;
    private final Outputs outputs;
    private final float pitch;
    private final ToDoubleFunction<TickContext> yaw;
    private final int holdTicks;
    private final boolean silent;
    private int held;

    static HunterAscentLook keepYaw(Outputs outputs, float pitch) { return new HunterAscentLook(outputs, pitch, ctx -> ctx.sensors().yaw(), Integer.MAX_VALUE, false); }

    static boolean straightUp(float pitch) { return Math.abs(pitch - STRAIGHT_UP_DEGREES) <= Conditions.LOOK_TOLERANCE; }

    static HunterAscentLook facing(Outputs outputs, float pitch, DoubleSupplier yaw, int holdTicks) {
        return new HunterAscentLook(outputs, pitch, ctx -> yaw.getAsDouble(), holdTicks, true);
    }

    private HunterAscentLook(Outputs outputs, float pitch, ToDoubleFunction<TickContext> yaw, int holdTicks, boolean silent) {
        super("ascent-look");
        this.outputs = outputs;
        this.pitch = pitch;
        this.yaw = yaw;
        this.holdTicks = holdTicks;
        this.silent = silent;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected void onActionStart(TickContext ctx) { held = 0; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        outputs.look(ctx.owner(), new LookIntent((float) yaw.applyAsDouble(ctx), pitch, silent));
        if (++held >= holdTicks) return Success.INSTANCE;
        return new Running("holding the ascent look");
    }
}
