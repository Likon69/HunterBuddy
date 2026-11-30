package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

final class HunterClimbScope extends Decorator {
    private final HunterAscentShaft shaft;
    private final Supplier<BlockPos> feet;
    private final boolean resuming;

    HunterClimbScope(HunterAscentShaft shaft, Supplier<BlockPos> feet, boolean resuming, Node child) {
        super("rocket-climb-scope", child);
        this.shaft = shaft;
        this.feet = feet;
        this.resuming = resuming;
    }

    @Override
    protected void onStart(TickContext ctx) {
        shaft.beginClimb(feet.get(), resuming);
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        return child().execute(ctx);
    }

    @Override
    protected void onStop(TickContext ctx, ExitReason reason) {
        shaft.endClimb(interruptedFromOutside(reason));
    }

    static boolean interruptedFromOutside(ExitReason reason) { return reason == ExitReason.PREEMPTED || reason == ExitReason.GUARD_LOST; }
}
