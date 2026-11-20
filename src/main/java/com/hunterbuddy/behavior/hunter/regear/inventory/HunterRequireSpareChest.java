package com.hunterbuddy.behavior.hunter.regear.inventory;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterRequireSpareChest extends Action {
    private final HunterRoute route;
    private final HunterRegearChest chest;

    public HunterRequireSpareChest(HunterRoute route, HunterRegearChest chest) {
        super("require-spare-ender-chest");
        this.route = route;
        this.chest = chest;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (chest.present(route.world())) return Success.INSTANCE;
            int carried = route.regear().needs().enderChests();
            int floor = route.regear().needs().enderChestFloor();
            if (chest == route.regear().spare()) floor++;
            if (carried <= floor) return fail(FailureCode.REFUSED, "no spare ender chest: " + carried + " carried, more than " + floor + " required before placing");
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
