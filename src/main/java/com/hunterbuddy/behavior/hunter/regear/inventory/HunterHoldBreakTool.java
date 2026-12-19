package com.hunterbuddy.behavior.hunter.regear.inventory;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegear;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import net.minecraft.world.item.Items;

public final class HunterHoldBreakTool extends Action {
    private final HunterRoute route;
    private final HunterRegearChest chest;

    public HunterHoldBreakTool(HunterRoute route, HunterRegearChest chest) {
        super("hold-break-tool");
        this.route = route;
        this.chest = chest;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            int slot = route.world().findSlot(HunterRegear::breakPickaxe);
            if (slot < 0) return fail(FailureCode.MISSING_ITEM, "no pickaxe without silk touch in the hotbar");
            if (!chest.baselined()) {
                chest.startBreaking(route.world().count(Items.OBSIDIAN));
            }
            route.regear().holdTool(chest.pos(), slot);
            route.regear().save(ctx, chest.name() + "-chest-breaking");
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
