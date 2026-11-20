package com.hunterbuddy.behavior.nodes.mining;

import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.mining.MineSiteContext;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

public final class TryMiningChoice extends Decorator {
    private final MineSiteContext mine;
    private final Supplier<BlockPos> choice;

    public TryMiningChoice(MineSiteContext mine, Supplier<BlockPos> choice, Node child) {
        super("try-next-choice-before-any-unconfirmed-break", child);
        this.mine = mine;
        this.choice = choice;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        NodeResult result = child().execute(ctx);
        if (result instanceof Failure failure && mine.facts.pending == null && mine.facts.outcome.isEmpty()
            && (failure.code() == FailureCode.UNREACHABLE || failure.code() == FailureCode.TIMEOUT
                || failure.code() == FailureCode.NOT_CONFIRMED || failure.code() == FailureCode.REFUSED)) {
            mine.rejected.add(choice.get());
            return Success.INSTANCE;
        }
        return result;
    }
}
