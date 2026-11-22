package com.hunterbuddy.behavior.hunter.flight.takeoff;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.If;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.trees.flight.FlightTakeoffTree;
import com.hunterbuddy.behavior.trees.navigation.ExitWaterTree;

public final class HunterTakeoffTree {
    private static final int ATTEMPT_TICKS = 600;

    private HunterTakeoffTree() {}

    public static Node attempt(FlightPlan plan, HunterTakeoffOwner owner) {
        return new HunterRecordTakeoff(owner, new Timeout(ATTEMPT_TICKS, new Selector("takeoff-by-mode",
            new If(new Condition("water-takeoff", sensors -> owner.mode() == HunterTakeoffMode.WATER),
                ExitWaterTree.surfaceAndJump(plan.world(), plan.outputs())),
            new If(new Condition("in-place-takeoff", sensors -> owner.mode() == HunterTakeoffMode.IN_PLACE),
                FlightTakeoffTree.inPlace(plan)))));
    }
}
