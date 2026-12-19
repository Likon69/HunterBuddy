package com.hunterbuddy.behavior.hunter.crossing.returns;

import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.runtime.TargetPoint;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterHoldOnSupport;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPortalWalkProgress;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalShape;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.regear.site.HunterBoxTree;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.SetValue;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.nodes.navigation.WalkTowards;
import com.hunterbuddy.behavior.nodes.recovery.Retry;
import com.hunterbuddy.behavior.nodes.timing.WaitUntil;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.world.PlaceBlock;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public final class HunterArrivalFooting {
    private static final int PLACE_TICKS = 100;
    private static final int PLACE_ATTEMPTS = 3;
    private static final int WALK_TICKS = 100;
    private static final double STAND_RADIUS = 0.3;

    private final HunterCheckContext check;
    private final Key<BlockPos> block = new Key<>("hunter-arrival-footing", BlockPos.class, Scope.OWNER, false);
    private final Key<TargetPoint> stand = new Key<>("hunter-arrival-stand", TargetPoint.class, Scope.OWNER, false);
    private HunterFootingCell cell;
    private boolean active;

    public HunterArrivalFooting(HunterCheckContext check) {
        this.check = check;
    }

    public boolean needed() {
        HunterRoute route = check.route();
        if (active) return true;
        if (HunterArrivalPortalKind.of(route) == null) return false;
        HunterPortalShape shape = HunterPortalShape.nearby(route.world(), route.world().feet());
        if (shape == null || !shape.contains(route.world().feet())) return false;
        cell = HunterFootingCell.find(route.world(), shape, route.player().x(), route.player().z());
        return cell != null;
    }

    public boolean neededToLeaveCooldown() {
        HunterRoute route = check.route();
        if (active) return true;
        HunterPortalShape shape = HunterPortalShape.nearby(route.world(), route.world().feet());
        if (shape == null || !shape.contains(route.world().feet())) return false;
        cell = HunterFootingCell.replaceableBeside(route.world(), shape, route.player().x(), route.player().z());
        return cell != null;
    }

    public Node build() {
        HunterRoute route = check.route();
        return new Sequence("place-obsidian-beside-the-frame", HunterBoxTree.obsidianReady(route), new SetValue<>(block, ctx -> begin()),
            placeSupport(route), confirmSupport(route), walkOntoSupport(route), settle(route), new SetValue<>(block, ctx -> finish()));
    }

    private Node placeSupport(HunterRoute route) {
        Node place = new WithLease(Set.of(Resource.SLOT, Resource.LOOK, Resource.INTERACT), LeasePolicy.WAIT,
            PlaceBlock.boxAgainstAir(block, stack -> stack.is(Items.OBSIDIAN), route.world(), route.outputs()));
        return new Retry(PLACE_ATTEMPTS, 0, new Timeout(PLACE_TICKS, place));
    }

    private Node confirmSupport(HunterRoute route) {
        return new Sequence("confirm-arrival-support",
            new WaitUntil(new Condition("support-confirmed-in-world", sensors -> route.world().state(cell.block()).is(Blocks.OBSIDIAN)), PLACE_TICKS),
            new InventoryMilestone("note-footing-placed", ctx -> route.runtime().log("ARRIVAL_FOOTING placed=true side=" + cell.sideLetter())));
    }

    private Node walkOntoSupport(HunterRoute route) {
        return new Sequence("walk-onto-arrival-support",
            new SetValue<>(stand, ctx -> new TargetPoint(cell.stand().getX() + 0.5, cell.stand().getY(), cell.stand().getZ() + 0.5)),
            new Deferred("walk-to-chosen-arrival-support", () -> new Timeout(WALK_TICKS, new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT,
                HunterPortalWalkProgress.toward(cell.stand(), new WalkTowards(stand, STAND_RADIUS, route.world(), route.outputs()))))));
    }

    private Node settle(HunterRoute route) {
        return HunterHoldOnSupport.during(route, () -> cell.block(), new WaitUntil(new Condition("grounded-on-arrival-support",
            sensors -> sensors.onGround() && HunterHoldOnSupport.onSupport(route.world().feet(), cell.block())), WALK_TICKS));
    }

    public Node noteFailure() {
        return new InventoryMilestone("note-footing-failed", ctx -> {
            active = false;
            check.route().runtime().log("ARRIVAL_FOOTING failed obsidian=" + check.route().player().obsidian());
        });
    }

    private BlockPos begin() {
        active = true;
        check.route().runtime().log("ARRIVAL_FOOTING started side=" + cell.sideLetter());
        return cell.block();
    }

    private BlockPos finish() {
        active = false;
        check.route().runtime().log("ARRIVAL_FOOTING stable=true side=" + cell.sideLetter());
        return cell.block();
    }
}
