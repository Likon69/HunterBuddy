package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import net.minecraft.util.math.BlockPos;

public final class HunterNoteDropAnchor extends Action {
    private final HunterRoute route;
    private final Key<BlockPos> anchor;

    public HunterNoteDropAnchor(HunterRoute route, Key<BlockPos> anchor) { super("note-regear-drop-anchor"); this.route = route; this.anchor = anchor; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            BlockPos block = ctx.bb().get(ctx.owner(), anchor).orElse(null);
            if (block == null) return fail(FailureCode.NO_OPTION, "regear anchor is missing");
            route.regear().drop().noteAnchor(block.toImmutable());
            route.regear().drop().log(route, "REGEAR_STALL", "attempt=" + (route.regear().recovery().platformFailures() + 1), block);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
