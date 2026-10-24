package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.Scope;
import com.hunterbuddy.behavior.nodes.FireRocket;
import com.hunterbuddy.behavior.nodes.Parallel;
import com.hunterbuddy.behavior.nodes.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.RestartPolicy;
import com.hunterbuddy.behavior.nodes.SelectSlot;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.SetValue;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.nodes.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.util.Rockets;
import java.util.Set;

final class HunterLavaGlideTree {
    private static final Key<Integer> ROCKET = new Key<>("hunter-lava-glide-rocket", Integer.class, Scope.OWNER, false);
    private static final Set<Resource> CLIMB_RESOURCES = Set.of(Resource.LOOK, Resource.SLOT, Resource.INTERACT, Resource.ROCKETS);
    private static final int CLIMB_TICKS = 100;
    private static final int ROCKET_TICKS = 100;

    private HunterLavaGlideTree() {}

    static Node build(HunterRoute route) {
        return new Timeout(CLIMB_TICKS, new Sequence("catch-glide-toward-lava", new HunterNoteLavaGlide(route),
            new WithLease(CLIMB_RESOURCES, LeasePolicy.WAIT, pitchUpWhileFiring(route))));
    }

    private static Node pitchUpWhileFiring(HunterRoute route) {
        return new Parallel("pitch-up-until-clear-while-firing-one-rocket", ParallelPolicy.MAIN, RestartPolicy.ONCE,
            new HunterPitchUpFromLava(route), fireRocket(route));
    }

    private static Node fireRocket(HunterRoute route) {
        return new Timeout(ROCKET_TICKS, new Sequence("fire-rocket-upward",
            new SetValue<>(ROCKET, ctx -> route.world.findSlot(Rockets::isPlain)),
            new SelectSlot(Rockets::isPlain, true, route.world, route.outputs), new FireRocket(ROCKET, route.outputs)));
    }
}
