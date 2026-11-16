package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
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
            int slot = route.world.findSlot(HunterRegear::obsidianPickaxe);
            if (slot < 0) return fail(FailureCode.MISSING_ITEM, "no obsidian pickaxe in the hotbar");
            route.regear.holdTool(pos, slot);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
