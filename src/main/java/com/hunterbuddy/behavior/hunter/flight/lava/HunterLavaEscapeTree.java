package com.hunterbuddy.behavior.hunter.flight.lava;

import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.hunter.regear.site.HunterBoxTree;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.world.PlaceBlock;
import com.hunterbuddy.behavior.nodes.recovery.Retry;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;

public final class HunterLavaEscapeTree {
    private static final int ESCAPE_TICKS = 600;
    private static final int SWIM_TICKS = 200;
    private static final int PLACE_TICKS = 100;
    private static final int PLACE_ATTEMPTS = 3;
    private static final int WALK_TICKS = 120;
    private static final int FIND_TICKS = 20;
    private static final int RETRY_MARGIN_TICKS = 20;

    private HunterLavaEscapeTree() {}

    public static Node build(HunterRoute route) {
        return new Timeout(ESCAPE_TICKS, new Sequence("escape-lava", new HunterNoteLavaEscapeStart(route),
            new Selector("exit-by-shorter-shore-or-surface", shoreExit(route), surfaceExit(route)), new HunterNoteLavaEscaped(route)));
    }

    public static Node moveBeforeRetry(HunterRoute route) {
        int ticks = route.settings().integer("lava-escape-retry-ticks");
        return new Timeout(ticks + RETRY_MARGIN_TICKS, new WithLease(Set.of(Resource.MOVEMENT), LeasePolicy.WAIT, new HunterSwimAside(route, ticks)));
    }

    private static Node shoreExit(HunterRoute route) {
        Key<BlockPos> stand = new Key<>("hunter-lava-shore", BlockPos.class, Scope.OWNER, false);
        return new Sequence("exit-by-shore", step(route, "find-shore", new Timeout(FIND_TICKS, new HunterFindLavaShore(route, stand))),
            new HunterNoteLavaExit(route, HunterLavaExit.SHORE), step(route, "walk-to-shore", new Timeout(WALK_TICKS, aimedMove(new HunterWalkToShore(route, stand)))));
    }

    private static Node surfaceExit(HunterRoute route) {
        Key<BlockPos> block = new Key<>("hunter-lava-surface-block", BlockPos.class, Scope.OWNER, false);
        return new Sequence("exit-by-surface", new HunterNoteLavaExit(route, HunterLavaExit.SURFACE),
            step(route, "swim-to-surface", new Timeout(SWIM_TICKS, new WithLease(Set.of(Resource.MOVEMENT), LeasePolicy.WAIT, new HunterSwimToLavaSurface(route)))),
            step(route, "obsidian-ready", HunterBoxTree.obsidianReady(route)),
            placeAndClimb(route, block, "first-surface-block"),
            new Selector("two-air-cells-or-second-surface-block", new Condition("two-air-cells-at-feet",
                sensors -> HunterLavaTerrain.twoAirCellsAtFeet(route.world(), sensors)), placeAndClimb(route, block, "second-surface-block")),
            step(route, "air-box-without-elytra", HunterLavaFallTree.startAirBoxWithoutElytra(route, block)));
    }

    private static Node placeAndClimb(HunterRoute route, Key<BlockPos> block, String name) {
        return new Sequence(name, step(route, name + ":choose", new HunterChooseSurfaceBlock(route, block)),
            step(route, name + ":place", new Selector("already-placed-or-place",
                new Condition("surface-block-already-placed", sensors -> HunterLavaTerrain.surfaceBlockStands(route.world(), sensors)),
                new Retry(PLACE_ATTEMPTS, 0, new Timeout(PLACE_TICKS, new WithLease(Set.of(Resource.SLOT, Resource.LOOK,
                    Resource.INTERACT), LeasePolicy.WAIT,
                    PlaceBlock.boxAgainstAir(block, stack -> stack.isOf(Items.OBSIDIAN), route.world(), route.outputs())))))),
            step(route, name + ":climb", new Timeout(WALK_TICKS, aimedMove(new HunterClimbOntoBlock(route, block)))));
    }

    private static Node step(HunterRoute route, String name, Node child) {
        return new HunterLogFailedStep(name, child, route.runtime()::log);
    }

    private static Node aimedMove(Node move) {
        return new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT, move);
    }
}
