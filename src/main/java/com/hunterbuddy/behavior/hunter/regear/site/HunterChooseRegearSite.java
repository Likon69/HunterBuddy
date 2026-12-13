package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegear;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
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
            HunterRegear regear = route.regear();
            HunterRegearBox box = regear.box();
            if (!box.known()) return fail(FailureCode.UNREACHABLE, "no regear box to hold the service ender chest and the supply shulker");
            if (!route.navigation().areaTargets().platform(box.center())) return fail(FailureCode.UNREACHABLE, "regear floor outside area");
            BlockPos service = box.serviceCell();
            BlockPos shulker = box.shulkerCell();
            if (service.equals(regear.service().pos()) && shulker.equals(regear.supply().position())) return Success.INSTANCE;
            regear.service().locate(service.toImmutable());
            regear.supply().locate(shulker);
            route.runtime().log("REGEAR_SITE service=" + service.toShortString() + " shulker=" + shulker.toShortString());
            regear.save(ctx, "site");
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
