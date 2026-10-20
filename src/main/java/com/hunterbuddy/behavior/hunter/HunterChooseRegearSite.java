package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import net.minecraft.util.math.BlockPos;

public final class HunterChooseRegearSite extends Action {
    private final HunterRoute route;

    public HunterChooseRegearSite(HunterRoute route) {
        super("choose-regear-site");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterRegear regear = route.regear;
            HunterRegearBox box = regear.box;
            if (!box.known()) return fail(FailureCode.UNREACHABLE, "no regear box to hold the service ender chest and the supply shulker");
            BlockPos service = box.serviceCell();
            BlockPos shulker = box.shulkerCell();
            if (service.equals(regear.service.pos) && shulker.equals(regear.shulkerPos)) return Success.INSTANCE;
            regear.service.pos = service.toImmutable();
            regear.shulkerPos = shulker.toImmutable();
            route.runtime.log("REGEAR_SITE service=" + service.toShortString() + " shulker=" + shulker.toShortString());
            regear.save(ctx, "site");
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
