package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import net.minecraft.util.math.BlockPos;

public final class HunterAwaitDropSupport extends Action {
    private final Key<BlockPos> anchor;

    public HunterAwaitDropSupport(Key<BlockPos> anchor) { super("await-standing-on-drop-anchor"); this.anchor = anchor; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            BlockPos floor = ctx.bb().get(ctx.owner(), anchor).orElse(null);
            if (floor == null) return fail(FailureCode.NO_OPTION, "drop support is missing");
            if (HunterAnchorSupport.onCell(ctx.sensors(), floor)) return Success.INSTANCE;
            if (ctx.sensors().onGround()) return fail(FailureCode.UNREACHABLE, "touched down away from the drop anchor");
            return new Running("waiting to stand on the drop anchor");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
