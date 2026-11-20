package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import net.minecraft.util.math.BlockPos;

public final class HunterNotePlacedBlock extends Action {
    private final HunterCheckContext check;
    private final BlockPos pos;
    private final Key<BlockPos> key;

    public HunterNotePlacedBlock(HunterCheckContext check, BlockPos pos) {
        super("note-placed-block");
        this.check = check; this.pos = pos.toImmutable(); this.key = null;
    }

    public HunterNotePlacedBlock(HunterCheckContext check, Key<BlockPos> key) {
        super("note-placed-block");
        this.check = check; this.pos = null; this.key = key;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            BlockPos block = key == null ? pos : ctx.bb().get(ctx.owner(), key).orElse(null);
            if (block == null) return fail(FailureCode.NO_OPTION, "crossing block position is missing");
            if (!check.portalState().placed().contains(block)) check.portalState().notePlaced(block.toImmutable());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
