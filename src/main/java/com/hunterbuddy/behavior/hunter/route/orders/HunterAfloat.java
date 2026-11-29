package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterSwimUp;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Parallel;
import com.hunterbuddy.behavior.nodes.flow.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.nodes.recovery.RestartPolicy;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.nodes.timing.WaitUntil;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;
import java.util.function.Predicate;

public final class HunterAfloat {
    static final int HOLD_TICKS = 200;
    private static final double STILL_SPEED = 0.05;

    private HunterAfloat() {}

    static boolean still(Sensors sensors) {
        return sensors.inWater() && !sensors.submerged() && !sensors.inLava() && !sensors.gliding()
            && Math.hypot(sensors.velocityX(), sensors.velocityZ()) < STILL_SPEED && Math.abs(sensors.velocityY()) < STILL_SPEED;
    }

    static boolean inWaterOutOfLava(Sensors sensors) { return (sensors.inWater() || sensors.submerged()) && !sensors.inLava() && !sensors.gliding(); }

    static boolean headOut(Sensors sensors) { return sensors.inWater() && !sensors.submerged() && !sensors.inLava() && !sensors.gliding(); }

    static Node holdSurface(HunterRoute route) {
        return holdSurface(route, sensors -> HunterRequireLandedDry.notLanded(route, sensors) == null);
    }

    static Node holdSurface(HunterRoute route, Predicate<Sensors> landedDry) {
        Predicate<Sensors> safe = sensors -> headOut(sensors) || landedDry.test(sensors);
        Node waiting = new Sequence("wait-head-out-then-still",
            new WaitUntil(new Condition("head-out-or-landed", safe::test), Integer.MAX_VALUE),
            new Selector("still-or-bounded", new WaitUntil(new Condition("afloat-and-still-or-landed", sensors -> still(sensors) || landedDry.test(sensors)), HOLD_TICKS), new Succeed()),
            new WaitUntil(new Condition("head-still-out-or-landed", safe::test), Integer.MAX_VALUE));
        return new Parallel("hold-surface-until-head-out", ParallelPolicy.MAIN, RestartPolicy.ONCE, waiting,
            new WithLease(Set.of(Resource.MOVEMENT), LeasePolicy.WAIT, new HunterSwimUp(route.outputs())), new HunterWatchSubmerged(route));
    }
}
