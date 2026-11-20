package com.hunterbuddy.behavior.hunter.regear.recovery;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterRegearChest;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegear;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class HunterForgetItems extends Action {
    private final HunterRoute route;

    public HunterForgetItems(HunterRoute route) {
        super("forget-regear-items");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterRegear regear = route.regear();
            Set<String> left = new LinkedHashSet<>();
            for (HunterRegearChest chest : List.of(regear.service(), regear.spare())) {
                if (chest.placed() && chest.present(route.world())) left.add("ender-chest@" + chest.pos().toShortString());
            }
            left.forEach(item -> route.runtime().log("REGEAR_ITEM_LEFT " + item));
            regear.forgetItems(ctx);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
