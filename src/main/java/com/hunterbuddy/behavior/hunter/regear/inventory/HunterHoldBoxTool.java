package com.hunterbuddy.behavior.hunter.regear.inventory;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegear;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import net.minecraft.util.math.BlockPos;

public final class HunterHoldBoxTool extends Action {
    private final HunterRoute route;
    private final BlockPos pos;

    public HunterHoldBoxTool(HunterRoute route, BlockPos pos) {
        super("hold-box-tool");
        this.route = route;
        this.pos = pos.toImmutable();
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            int slot = route.world().findSlot(HunterRegear::obsidianPickaxe);
            if (slot < 0) return fail(FailureCode.MISSING_ITEM, "no obsidian pickaxe in the hotbar");
            route.regear().holdTool(pos, slot);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
