package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.ExitReason;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.Guard;
import com.hunterbuddy.behavior.nodes.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.Selector;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.SteadyFlight;
import com.hunterbuddy.behavior.nodes.StopBot;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.nodes.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.trees.FlyToTree;
import java.util.Set;

public final class HunterPilotTree {
    private HunterPilotTree() {}

    public static Node build(HunterRoute route) {
        FlightPlan hold = new FlightPlan(route.world::feet, () -> route.home, false, route.world, route.baritone, route.outputs);
        Node acquire = new Timeout(route.settings.integer("acquire-seconds") * 20,
            new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT,
                new SteadyFlight(hold, new HunterAcquire(route))));
        Node mission = new Sequence("hunter-acquire-follow-and-return", acquire,
            new InventoryMilestone("hunter-transfer-pilot-claim-to-flight-scope", ctx -> route.outputs.flight().releasePilot(ctx.owner())),
            new Deferred("hunter-build-continuous-trail-flight", () -> {
                FlightPlan plan = new FlightPlan(() -> route.target == null ? route.home : route.target, () -> route.home,
                    false, route.world, route.baritone, route.outputs);
                return new HunterFlight(route, plan, new HunterRouteBrain(route));
            }), StopBot.withReason(ExitReason.COMPLETED, ctx -> route.result));
        Node fallback = new Sequence("hunter-return-home-after-flight-failure",
            new InventoryMilestone("hunter-log-failure-return", ctx -> route.runtime.log("FAILURE_RETURN_BEGIN reason=" + route.result)),
            new Guard(new Condition("hunter-home-world-and-roof-safe", sensors -> route.world.available() && route.homeWorld.equals(route.world.storageKey())
                && (route.dimension != HunterDimension.NETHER || sensors.y() >= 128)),
                FlyToTree.build(() -> route.home, () -> route.home, true, route.world, route.baritone, route.outputs)),
            StopBot.withReason(ExitReason.FAILED, ctx -> route.result));
        return new HunterPilotSession(route, new Selector("hunter-mission-with-home-fallback",
            new HunterMissionAttempt(route, mission), fallback,
            StopBot.withReason(ExitReason.FAILED, ctx -> route.result + "; safe return unavailable or failed")));
    }
}
