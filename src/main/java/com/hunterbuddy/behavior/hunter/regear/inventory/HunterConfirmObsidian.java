package com.hunterbuddy.behavior.hunter.regear.inventory;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import net.minecraft.world.item.Items;

public final class HunterConfirmObsidian extends Action {
    private final HunterRoute route;
    private final HunterRegearChest chest;

    public HunterConfirmObsidian(HunterRoute route, HunterRegearChest chest) {
        super("confirm-obsidian");
        this.route = route;
        this.chest = chest;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            int carried = route.world().count(Items.OBSIDIAN);
            int confirmed = route.outputs().inventory().confirmedCount(stack -> stack.is(Items.OBSIDIAN));
            if (carried <= chest.baseline() || confirmed <= chest.baseline()) {
                return fail(FailureCode.NOT_CONFIRMED, "obsidian did not rise above " + chest.baseline() + ": " + carried + " carried, " + confirmed + " confirmed");
            }
            chest.confirmYield(carried, confirmed);
            route.runtime().log("REGEAR_OBSIDIAN chest=" + chest.name() + " gained=" + chest.gained() + " carried=" + carried);
            route.regear().save(ctx, chest.name() + "-obsidian-confirmed");
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
