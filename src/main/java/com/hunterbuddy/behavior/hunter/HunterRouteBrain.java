package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Composite;
import com.hunterbuddy.behavior.core.ExitReason;
import com.hunterbuddy.behavior.core.Failure;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.nodes.Timeout;

public final class HunterRouteBrain extends Composite {
    private final HunterRoute route;
    private int active = -1;

    public HunterRouteBrain(HunterRoute route) {
        super("hunter-route-stages",
            new Timeout(route.settings.integer("mission-minutes") * 1200, new HunterFollow(route)),
            new Timeout(route.settings.integer("transition-seconds") * 20, new HunterGap(route)),
            new Timeout(route.settings.integer("transition-seconds") * 20, new HunterSearch(route)),
            new Timeout(route.settings.integer("acquire-seconds") * 20, new HunterSelectFrontier(route)),
            new HunterTransitTimeout(route, new HunterTransit(route)),
            new Timeout(route.settings.integer("transition-seconds") * 20, new HunterRecover(route)),
            new HunterReturn(route));
        this.route = route;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        int selected = route.phase.ordinal();
        if (active >= 0 && active != selected) children().get(active).halt(ctx, ExitReason.COMPLETED);
        active = selected;
        NodeResult result = children().get(selected).execute(ctx);
        if (result instanceof Failure failure) {
            route.runtime.log("STAGE_FAILED stage=" + route.phase + " code=" + failure.code() + " reason=" + failure.reason());
            if (route.phase == HunterRoute.Phase.TRANSIT && route.next != null) {
                route.deferred.add(route.next.id());
                route.saved = null;
                route.phase = HunterRoute.Phase.SELECT;
            } else if (route.phase == HunterRoute.Phase.GAP || route.phase == HunterRoute.Phase.SEARCH || route.phase == HunterRoute.Phase.RECOVER) {
                route.endBranch("stage " + route.phase + ": " + failure.reason(), false);
            } else route.returnHome("stage " + route.phase + ": " + failure.reason());
        }
        return new Running("hunter route " + route.phase);
    }
}
