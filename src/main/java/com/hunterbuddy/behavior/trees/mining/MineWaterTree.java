package com.hunterbuddy.behavior.trees.mining;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.mc.mining.MineSiteContext;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.mining.FindMineBreathingPoint;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.SetValue;
import com.hunterbuddy.behavior.nodes.navigation.SwimUp;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.timing.WaitUntil;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;
import com.hunterbuddy.behavior.trees.navigation.GroundTravel;

public final class MineWaterTree {
    private MineWaterTree() {}

    public static Node build(MineSiteContext mine) {
        return new Sequence("recover-air-and-resume-mining",
            new Selector("native-air-pocket-or-existing-SwimUp",
                new Sequence("native-travel-to-known-air", new FindMineBreathingPoint(mine),
                    new Deferred("reach-air-with-Baritone", () -> GroundTravel.build(mine.breathingPoint, 0,
                        mine.baritone, mine.outputs))),
                new Sequence("existing-water-ascent", new WaitUntil(new Condition("native movement finished", sensors -> {
                    var nativeMove = mine.baritone.capture();
                    return !nativeMove.inControl() && !nativeMove.pathing() && !nativeMove.calcInProgress();
                }), 100), new SetValue<>(mine.swimKey, ctx -> mine.world.feet()),
                    new Timeout(200, new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT,
                        new SwimUp(mine.swimKey, mine.world, mine.outputs))))),
            new WaitUntil(new Condition("air recovered", sensors -> sensors.air() >= 280), 160));
    }
}
