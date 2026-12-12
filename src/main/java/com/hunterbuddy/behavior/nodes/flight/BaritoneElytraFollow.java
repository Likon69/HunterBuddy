package com.hunterbuddy.behavior.nodes.flight;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.navigation.BaritoneBridge;
import com.hunterbuddy.behavior.resource.Outputs;
import java.util.function.BooleanSupplier;
import net.minecraft.util.math.BlockPos;

public final class BaritoneElytraFollow extends BaritoneElytraAction {
    private final Outputs outputs;
    private final BooleanSupplier frontierTransit;
    private BlockPos restartedAfterLanding;

    public BaritoneElytraFollow(Key<BlockPos> destination, BaritoneBridge bridge, Outputs outputs, Runnable airborne,
                               BooleanSupplier frontierTransit) {
        super("baritone-elytra-follow", destination, bridge, outputs, airborne);
        this.outputs = outputs;
        this.frontierTransit = frontierTransit;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        super.onActionStart(ctx);
        restartedAfterLanding = null;
    }

    @Override
    protected NodeResult beforeCommand(TickContext ctx, BlockPos destination) {
        if (!destination.equals(lastCommanded)) restartedAfterLanding = null;
        if (ctx.sensors().onGround() && !ctx.sensors().gliding()) {
            if (!destination.equals(lastCommanded)) outputs.restartElytra(ctx.owner(), destination);
            else if (flew() && outputs.completedElytra(destination)) {
                if (destination.equals(restartedAfterLanding)) {
                    return frontierTransit.getAsBoolean() ? fail(FailureCode.UNREACHABLE, "elytra landed again before reaching the frontier")
                        : fail(FailureCode.TAKEOFF_FAILED, "elytra ended on the ground and did not take off again");
                }
                outputs.restartElytra(ctx.owner(), destination);
                restartedAfterLanding = destination;
            }
        }
        return null;
    }

    @Override
    protected NodeResult afterCommand(TickContext ctx, BlockPos destination) {
        return new Running("Baritone continues toward trail target=" + destination);
    }
}
