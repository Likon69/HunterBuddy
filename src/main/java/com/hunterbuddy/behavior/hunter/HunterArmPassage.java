package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterArmPassage extends Action {
    private final HunterCheckContext check;
    private final HunterDimension target;

    public HunterArmPassage(HunterCheckContext check, HunterDimension target) {
        super("arm-passage-when-inside"); this.check = check; this.target = target;
        limit(check.route.settings.integer("portal-stage-seconds") * 20);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            var route = check.route;
            HunterPortalShape portal = check.portal(target);
            if (!route.passage.armed() && portal.contains(route.world.feet()) && HunterPortalShape.portal(route.world, route.world.feet()) && route.passage.arm(target)
                && target == check.targetDimension) {
                check.departedAt = System.currentTimeMillis();
                check.source = new HunterCheckPoint(route.world.client().player.getX(), route.world.client().player.getY(), route.world.client().player.getZ());
                check.nether = check.originDimension == HunterDimension.NETHER ? check.source : check.projected(check.source);
                check.expected = check.projected(check.source);
                route.runtime.checks().rememberPortal(check.originDimension, new HunterPortal("check:" + check.id + ":source", portal.base().getX(), portal.base().getY(), portal.base().getZ(),
                    check.site == null ? HunterPortal.Source.OBSERVED : HunterPortal.Source.OWN, System.currentTimeMillis()));
            }
            return new Running("waiting inside portal for dimension change");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
