package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import java.util.function.Function;
import net.minecraft.util.math.BlockPos;

final class HunterRetargetMine extends Action {
    private final Key<BlockPos> key;
    private final Function<TickContext, BlockPos> target;

    HunterRetargetMine(Key<BlockPos> key, Function<TickContext, BlockPos> target) {
        super("retarget-mine");
        this.key = key;
        this.target = target;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        BlockPos lowest = target.apply(ctx);
        if (lowest != null) ctx.bb().set(ctx.owner(), key, lowest);
        return new Running("following the lowest block over the body");
    }
}
