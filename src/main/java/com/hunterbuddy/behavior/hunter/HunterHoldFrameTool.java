package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import net.minecraft.util.math.BlockPos;

public final class HunterHoldFrameTool extends Action {
    private final HunterCheckContext check;
    private final BlockPos pos;

    public HunterHoldFrameTool(HunterCheckContext check, BlockPos pos) {
        super("hold-frame-tool");
        this.check = check; this.pos = pos.toImmutable();
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            check.route.outputs.mining().trackTemporaryBlock(pos);
            check.route.outputs.mining().holdTool(pos, 5);
            check.toolHeld = true;
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
