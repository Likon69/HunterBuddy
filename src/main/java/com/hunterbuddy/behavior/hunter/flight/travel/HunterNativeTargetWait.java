package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import net.minecraft.util.math.BlockPos;

public final class HunterNativeTargetWait {
    private static final int TARGET_WAIT_TICKS = 100;
    private int missingTicks;

    void reset() { missingTicks = 0; }

    BlockPos observe(BlockPos desired) {
        if (desired != null) reset();
        else if (++missingTicks >= TARGET_WAIT_TICKS)
            throw new OperationFailure(FailureCode.NO_OPTION, "known-terrain flight target missing for " + TARGET_WAIT_TICKS + " ticks");
        return desired;
    }
}
