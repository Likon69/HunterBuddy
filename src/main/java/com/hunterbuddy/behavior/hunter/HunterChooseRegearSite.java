package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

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
            if (regear.service.pos != null && (regear.service.placed || regear.near(regear.service.pos))) return Success.INSTANCE;
            HunterRegearSite site = HunterRegearSite.find(route.world);
            if (site == null) return fail(FailureCode.UNREACHABLE, "no safe dry cells beside the bot for the service ender chest and the supply shulker");
            regear.service.pos = site.service();
            regear.shulkerPos = site.shulker();
            route.runtime.log("REGEAR_SITE service=" + site.service().toShortString() + " shulker=" + site.shulker().toShortString());
            regear.save(ctx, "site");
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
