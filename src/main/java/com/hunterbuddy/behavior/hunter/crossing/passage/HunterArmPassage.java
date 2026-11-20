package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalFrames;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalShape;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;

public final class HunterArmPassage extends Action {
    private final HunterCheckContext check;
    private final HunterDimension target;

    public HunterArmPassage(HunterCheckContext check, HunterDimension target) {
        super("arm-passage-when-inside"); this.check = check; this.target = target;
        limit(check.route().settings().integer("portal-stage-seconds") * 20);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            var route = check.route();
            HunterPortalShape portal = check.portal(target);
            if (!route.passage().armed() && check.portalContact() && route.passage().arm(target)
                && target == check.targetDimension()) {
                check.journey().armPassage(route);
                HunterPortalFrames.rememberOwn(route, check.originDimension(), portal);
            }
            return new Running("waiting inside portal for dimension change");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
