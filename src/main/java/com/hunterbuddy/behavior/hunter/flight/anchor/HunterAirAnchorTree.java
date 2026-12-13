package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.hunter.regear.site.HunterBoxTree;
import com.hunterbuddy.behavior.hunter.regear.site.HunterHoldPlacementReady;
import com.hunterbuddy.behavior.hunter.regear.site.HunterRegearBox;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.If;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterHoldOnSupport;
import com.hunterbuddy.behavior.nodes.flow.Parallel;
import com.hunterbuddy.behavior.nodes.flow.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.recovery.RestartPolicy;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.flow.While;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;
import net.minecraft.util.math.BlockPos;

public final class HunterAirAnchorTree {
    private static final int PLATFORM_TICKS = 1200;
    private static final int SUPPORT_TICKS = 600;
    private static final int PLACE_TICKS = 122;
    private static final int LAVA_SCAN_FROM = -4;
    private static final int LAVA_SCAN_TO = -1;

    private HunterAirAnchorTree() {}

    public static Node build(HunterRoute route, HunterDropFlight drop, HunterDropSite site) {
        return new Timeout(PLATFORM_TICKS, new Sequence("platform-in-air",
            new Condition("drop-column-allowed", sensors -> site.crossing() || site.dropColumnAllowed(sensors)),
            new Condition("no-lava-near-drop", sensors -> site.crossing() || noLavaBelow(route)),
            HunterAirDropTree.equipChestplate(route, drop, site::cutReady, site.crossing(), site::cutSafe, "platform-in-air"),
            dropOntoSupport(route, site)));
    }

    private static Node dropOntoSupport(HunterRoute route, HunterDropSite site) {
        Node support = chooseSupport(route, site);
        return site.crossing() ? support : new While(new Condition("no-lava-during-drop",
            sensors -> HunterGroundBelow.safeDuringFall(route.world(), sensors, route.settings().integer("lava-anchor-margin"))), support);
    }

    private static Node chooseSupport(HunterRoute route, HunterDropSite site) {
        return new Selector("existing-support-or-air-anchor",
            new If(new Condition("existing-portal-support", sensors -> site.existingSupport()), standOnExistingSupport(site)),
            new If(new Condition("new-air-anchor", sensors -> !site.existingSupport()), placeAnchor(route, site))).propagateFailures();
    }

    private static Node standOnExistingSupport(HunterDropSite site) {
        return new Timeout(SUPPORT_TICKS, new WithLease(Set.of(Resource.MOVEMENT), LeasePolicy.WAIT, site.standOnExistingSupport()));
    }

    private static Node placeAnchor(HunterRoute route, HunterDropSite site) {
        Key<BlockPos> anchor = new Key<>("hunter-box-anchor", BlockPos.class, Scope.OWNER, false);
        return new Sequence("air-anchor-in-burst",
            awaitWithPlacementReady(route, site.crossing()),
            HunterBoxTree.obsidianReady(route),
            placeOnce(route, site, anchor));
    }

    private static Node awaitWithPlacementReady(HunterRoute route, boolean crossing) {
        return new Timeout(SUPPORT_TICKS, new Parallel("await-anchor-with-placement-ready", ParallelPolicy.MAIN, RestartPolicy.ONCE,
            awaitAnchor(route, crossing), holdPlacementReady(route)));
    }

    private static Node awaitAnchor(HunterRoute route, boolean crossing) {
        return new WithLease(Set.of(Resource.MOVEMENT), LeasePolicy.WAIT, new HunterAwaitAnchor(route, crossing));
    }

    private static Node holdPlacementReady(HunterRoute route) {
        return new WithLease(Set.of(Resource.LOOK, Resource.SLOT), LeasePolicy.WAIT, new HunterHoldPlacementReady(route));
    }

    private static Node placeOnce(HunterRoute route, HunterDropSite site, Key<BlockPos> anchor) {
        return new Sequence("place-anchor",
            new Condition("anchor-column-allowed", sensors -> site.crossing() || site.dropColumnAllowed(sensors)),
            new Condition("no-lava-near-anchor", sensors -> site.crossing() || noLavaBelow(route)),
            leasedPlacement(route, anchor, site),
            site.noteAnchor().apply(anchor));
    }

    private static Node leasedPlacement(HunterRoute route, Key<BlockPos> anchor, HunterDropSite site) {
        Node placement = new Timeout(PLACE_TICKS, new WithLease(Set.of(Resource.SLOT, Resource.LOOK, Resource.INTERACT), LeasePolicy.WAIT,
            new HunterPlaceUnderFall(route, anchor, true, site::anchorAllowed)));
        if (!site.crossing()) return placement;
        return HunterHoldOnSupport.during(route, () -> null, placement);
    }

    public static boolean noLavaBelow(HunterRoute route) {
        return !HunterRegearBox.lavaNear(route.world(), route.world().feet(), LAVA_SCAN_FROM, LAVA_SCAN_TO);
    }
}
