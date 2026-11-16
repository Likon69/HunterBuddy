package com.hunterbuddy.behavior.nodes;

import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.mc.BaritoneBridge;
import com.hunterbuddy.behavior.resource.Outputs;
import net.minecraft.util.math.BlockPos;

public final class BaritoneElytraFollow extends BaritoneElytraAction {
    private final Outputs outputs;
    public BaritoneElytraFollow(Key<BlockPos> destination, BaritoneBridge bridge, Outputs outputs, Runnable airborne) {
        super("baritone-elytra-follow", destination, bridge, outputs, airborne);
        this.outputs = outputs;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult beforeCommand(TickContext ctx, BlockPos destination) {
        if (ctx.sensors().onGround() && !ctx.sensors().gliding()
            && (lastCommanded == null || !lastCommanded.equals(destination))) outputs.restartElytra(ctx.owner(), destination);
        return null;
    }

    @Override
    protected NodeResult afterCommand(TickContext ctx, BlockPos destination) {
        return new Running("Baritone continues toward trail target=" + destination);
    }
}
