package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import net.minecraft.util.math.BlockPos;

public final class HunterNotePlacedBlock extends Action {
    private final HunterCheckContext check;
    private final BlockPos pos;

    public HunterNotePlacedBlock(HunterCheckContext check, BlockPos pos) {
        super("note-placed-block");
        this.check = check; this.pos = pos.toImmutable();
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (!check.placed.contains(pos)) check.placed.add(pos);
            check.route.outputs.mining().trackTemporaryBlock(pos);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
