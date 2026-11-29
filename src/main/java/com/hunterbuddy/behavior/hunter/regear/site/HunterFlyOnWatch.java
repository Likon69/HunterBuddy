package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegearRecovery;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

final class HunterFlyOnWatch extends Decorator {
    private final HunterRoute route;

    HunterFlyOnWatch(HunterRoute route, Node child) {
        super("watch-fly-on", child);
        this.route = route;
    }

    static HunterRegearRecovery.PlatformCause causeOf(NodeResult result) {
        return result instanceof Failure ? HunterRegearRecovery.PlatformCause.FLY_ON : HunterRegearRecovery.PlatformCause.NONE;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        NodeResult result = child().execute(ctx);
        if (!(result instanceof Running)) route.regear().recovery().notePlatformCause(causeOf(result));
        return result;
    }
}
