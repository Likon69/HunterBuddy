package com.hunterbuddy.behavior.nodes.world;

import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.world.MiningBridge;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;

public final class MiningBounds extends Decorator {
    private final MiningBridge mining;
    private final Predicate<BlockPos> rule;

    public MiningBounds(MiningBridge mining, Predicate<BlockPos> rule, Node child) {
        super("mining-bounded-by-real-zone", child);
        this.mining = mining;
        this.rule = rule;
    }

    @Override
    protected void onStart(TickContext ctx) {
        Predicate<BlockPos> previous = mining.breakRule();
        activation().defer(() -> mining.breakRule(previous));
        mining.breakRule(rule);
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        mining.breakRule(rule);
        return child().execute(ctx);
    }
}
