package com.hunterbuddy.behavior.farmer.mining;

import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import net.minecraft.util.math.BlockPos;

public final class MineSiteScope extends Decorator {
    private final MineSiteContext mine;

    public MineSiteScope(MineSiteContext mine, Node child) {
        super("mining-in-original-world", child);
        this.mine = mine;
    }

    @Override
    protected void onStart(TickContext ctx) {
        activation().defer(mine.outputs().mining()::releaseTool);
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        if (mine.facts() != null && !mine.facts().world().equals(mine.world().storageKey())) {
            mine.noteFailure("mining belongs to another world or dimension");
            return fail(FailureCode.REFUSED, mine.failure());
        }
        try {
            mine.refreshZone();
        } catch (IllegalStateException ex) {
            mine.refuseInvalidZone(ex);
            return fail(FailureCode.REFUSED, mine.failure());
        }
        NodeResult result = child().execute(ctx);
        if (result instanceof Failure failure) mine.noteFailure(failure.reason());
        return result;
    }

    @Override
    protected void onResume(TickContext ctx, long ticks, long ms) {
        mine.outputs().inventory().observePlayer();
        if (mine.facts() == null || mine.facts().pending() == null) return;
        mine.facts().noteReceiptVersion(mine.outputs().inventory().playerVersion() - 1);
        BlockPos point = BlockPos.fromLong(mine.facts().pending());
        if (!mine.facts().broken() && mine.world().loaded(point) && mine.world().cleared(point) && !mine.outputs().mining().confirmed(point)) {
            mine.work().removeBlock(point);
            mine.closeBlock(ctx, "resumed empty mining cell skipped without a server receipt at " + point.toShortString());
        }
    }

}
