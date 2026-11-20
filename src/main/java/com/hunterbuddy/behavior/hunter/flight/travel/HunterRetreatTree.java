package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAimAirApproach;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirApproach;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirLeg;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirStopSite;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterWatchAirFlight;
import com.hunterbuddy.behavior.hunter.regear.site.HunterRegearAirTree;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.flow.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import net.minecraft.util.math.BlockPos;

public final class HunterRetreatTree {
    private static final String NO_ANCHOR = "no safe air anchor at the retreat point";

    private HunterRetreatTree() {}

    public static Node build(HunterRoute route) {
        BlockPos target = target(route);
        BlockPos feet = route.world().feet();
        double distance = Math.hypot(target.getX() - feet.getX(), target.getZ() - feet.getZ());
        int budget = (int) Math.min(Integer.MAX_VALUE, Math.max(1, Math.ceil(20 * (distance / route.settings().decimal("transit-min-speed")
            + route.settings().integer("transit-margin-seconds")))));
        HunterAirStopSite site = new HunterAirStopSite(route, () -> target);
        HunterAirLeg leg = new HunterAirLeg(new HunterAirApproach(route, () -> target), new HunterWatchAirFlight(route), site::cutReady);
        return new Timeout(budget, new Sequence("retreat-in-air", new HunterAimAirApproach(leg.approach()),
            new ReactiveSelector("retreat-flight",
                new Guard(new Condition("retreat-point-reached", site::cutReady), HunterRegearAirTree.acceptSafeColumn()),
                new Guard(new Condition("retreat-passed-without-cut", leg::passedWithoutCut), HunterRegearAirTree.abandonPassedTarget()),
                new Guard(new Condition("fly-to-retreat", leg::flying), HunterRegearAirTree.flyAndWatch(route, leg, NO_ANCHOR)))));
    }

    static BlockPos target(HunterRoute route) {
        BlockPos feet = route.world().feet();
        double dx = feet.getX() - route.runState().found().x();
        double dz = feet.getZ() - route.runState().found().z();
        double length = Math.hypot(dx, dz);
        if (length == 0) {
            dx = -Math.cos(route.branch().heading());
            dz = -Math.sin(route.branch().heading());
            length = 1;
        }
        double distance = route.settings().integer("found-retreat");
        int y = route.runState().found().dimension() == HunterDimension.NETHER ? Math.min(feet.getY(), 120) : feet.getY();
        return new BlockPos((int) Math.round(route.runState().found().x() + dx / length * distance), y,
            (int) Math.round(route.runState().found().z() + dz / length * distance));
    }
}
