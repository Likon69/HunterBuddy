package com.hunterbuddy.modules.highwaynav.drive;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import baritone.api.pathing.goals.GoalBlock;
import net.minecraft.util.math.BlockPos;

final class BaritoneWalk {
    boolean busy() {
        IBaritone baritone = baritone();
        return baritone.getPathingBehavior().isPathing()
            || baritone.getPathingBehavior().getInProgress().isPresent()
            || baritone.getCustomGoalProcess().isActive();
    }

    void pathTo(BlockPos goal) {
        baritone().getCustomGoalProcess().setGoalAndPath(new GoalBlock(goal));
    }

    void cancelIfPathing() {
        IBaritone baritone = baritone();
        if (baritone.getPathingBehavior().isPathing()) baritone.getPathingBehavior().cancelEverything();
    }

    private static IBaritone baritone() {
        return BaritoneAPI.getProvider().getPrimaryBaritone();
    }
}
