package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalFrames;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalShape;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;

public final class HunterArmPassage extends Action {
    private final HunterCheckContext check;
    private final HunterDimension target;
    private int ticks;
    private int inside;
    private int outside;

    public HunterArmPassage(HunterCheckContext check, HunterDimension target) {
        super("arm-passage-when-inside"); this.check = check; this.target = target;
        limit(check.route().settings().integer("portal-stage-seconds") * 20);
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        ticks = 0;
        inside = 0;
        outside = 0;
    }

    private void noteInside(boolean contact) {
        if (contact) inside++;
        else outside++;
        if (++ticks % 20 != 0) return;
        check.route().runtime().log("PORTAL_INSIDE check=" + check.id() + " ticksInside=" + inside + " outsideTicks=" + outside);
        inside = 0;
        outside = 0;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            var route = check.route();
            HunterPortalShape portal = check.portal(target);
            if (!route.passage().armed() && check.feetInsideOwnPortal(target) && route.passage().arm(target)
                && target == check.targetDimension()) {
                check.journey().armPassage(route);
                if (check.outcome().flags().contains("REUSED_SOURCE")) HunterPortalFrames.rememberBorrowed(route, check.originDimension(), portal, HunterPortalFrames.ARM, check.id());
                else HunterPortalFrames.rememberOwn(route, check.originDimension(), portal, HunterPortalFrames.ARM, check.id());
            }
            noteInside(check.portalContact());
            return new Running("waiting inside portal for dimension change");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
