package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterExcludeRegearSite extends Action {
    private final HunterRoute route;

    public HunterExcludeRegearSite(HunterRoute route) {
        super("exclude-regear-site");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterRegear regear = route.regear;
            if (regear.walkTarget != null) regear.excludedSites.add(regear.walkTarget);
            route.runtime.log("REGEAR_SITE_EXCLUDED site=" + (regear.walkTarget == null ? "none" : regear.walkTarget.toShortString())
                + " excluded=" + regear.excludedSites.size() + "/" + HunterRegear.MAX_SITES + " reason=" + route.failure(ctx));
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
