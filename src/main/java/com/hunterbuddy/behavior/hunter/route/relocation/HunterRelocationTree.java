package com.hunterbuddy.behavior.hunter.route.relocation;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAimAirApproach;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirApproach;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterTravelTree;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.nodes.flow.Parallel;
import com.hunterbuddy.behavior.nodes.flow.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.recovery.RestartPolicy;
import com.hunterbuddy.behavior.nodes.timing.Timeout;

public final class HunterRelocationTree {
    private HunterRelocationTree() {}

    public static Node build(HunterRoute route, String reason) {
        HunterAirApproach approach = new HunterAirApproach(route, () -> route.regear().relocation().target());
        return new Sequence("relocate-for-the-user-order", new HunterPlanRelocation(route, reason),
            new Timeout(route.choice().budgetTicks(HunterRelocation.STEP_BLOCKS),
                new Parallel("relocation-flight", ParallelPolicy.MAIN, RestartPolicy.restart(Integer.MAX_VALUE),
                    new HunterReachRelocation(route, approach),
                    new Sequence("aim-then-fly-to-the-relocation-point", new HunterAimAirApproach(approach), HunterTravelTree.airborne(route, approach)))));
    }
}
