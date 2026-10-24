package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.Scope;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.If;
import com.hunterbuddy.behavior.nodes.Parallel;
import com.hunterbuddy.behavior.nodes.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.Retry;
import com.hunterbuddy.behavior.nodes.Selector;
import com.hunterbuddy.behavior.nodes.RestartPolicy;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.nodes.While;
import com.hunterbuddy.behavior.nodes.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;
import net.minecraft.util.math.BlockPos;

final class HunterAirAnchorTree {
    private static final int PLATFORM_TICKS = 1200;
    private static final int SUPPORT_TICKS = 600;
    private static final int PLACE_TICKS = 100;
    private static final int PLACE_ATTEMPTS = 3;
    private static final int LAVA_SCAN_FROM = -4;
    private static final int LAVA_SCAN_TO = -1;

    private HunterAirAnchorTree() {}

    static Node build(HunterRoute route, HunterDropFlight drop, HunterDropSite site) {
        return new Timeout(PLATFORM_TICKS, new Sequence("platform-in-air",
            new Condition("drop-column-allowed", site::dropColumnAllowed),
            new Condition("no-lava-near-drop", sensors -> noLavaBelow(route)),
            HunterAirDropTree.equipChestplate(route, drop, site::cutReady),
            dropOntoSupport(route, site)));
    }

    private static Node dropOntoSupport(HunterRoute route, HunterDropSite site) {
        return new While(new Condition("no-lava-during-drop", sensors -> HunterGroundBelow.safeDuringFall(route.world, sensors, route.settings.integer("lava-anchor-margin"))),
            new Selector("existing-support-or-air-anchor",
                new If(new Condition("existing-portal-support", sensors -> site.existingSupport()), standOnExistingSupport(site)),
                new If(new Condition("new-air-anchor", sensors -> !site.existingSupport()), placeAnchor(route, site))).propagateFailures());
    }

    private static Node standOnExistingSupport(HunterDropSite site) {
        return new Timeout(SUPPORT_TICKS, new WithLease(Set.of(Resource.MOVEMENT), LeasePolicy.WAIT, site.standOnExistingSupport()));
    }

    private static Node placeAnchor(HunterRoute route, HunterDropSite site) {
        Key<BlockPos> anchor = new Key<>("hunter-box-anchor", BlockPos.class, Scope.OWNER, false);
        return new Sequence("air-anchor-at-drift-threshold",
            awaitWithPlacementReady(route),
            HunterBoxTree.obsidianReady(route),
            new Retry(PLACE_ATTEMPTS, 0, placeOnce(route, site, anchor)));
    }

    private static Node awaitWithPlacementReady(HunterRoute route) {
        return new Timeout(SUPPORT_TICKS, new Parallel("await-anchor-with-placement-ready", ParallelPolicy.MAIN, RestartPolicy.ONCE,
            new WithLease(Set.of(Resource.MOVEMENT), LeasePolicy.WAIT, new HunterAwaitAnchor(route)),
            new WithLease(Set.of(Resource.LOOK, Resource.SLOT), LeasePolicy.WAIT, new HunterHoldPlacementReady(route))));
    }

    private static Node placeOnce(HunterRoute route, HunterDropSite site, Key<BlockPos> anchor) {
        return new Sequence("place-anchor",
            new Condition("anchor-column-allowed", site::dropColumnAllowed),
            new Condition("no-lava-near-anchor", sensors -> noLavaBelow(route)),
            new Timeout(PLACE_TICKS, new WithLease(Set.of(Resource.SLOT, Resource.LOOK, Resource.INTERACT), LeasePolicy.WAIT,
                new HunterPlaceUnderFall(route, anchor))),
            site.noteAnchor().apply(anchor));
    }

    private static boolean noLavaBelow(HunterRoute route) {
        return !HunterRegearBox.lavaNear(route.world, route.world.feet(), LAVA_SCAN_FROM, LAVA_SCAN_TO);
    }
}
