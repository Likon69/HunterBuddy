package com.hunterbuddy.behavior.hunter.crossing.check;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterStepOnto;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterNotePlacedBlock;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalGeometry;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalSite;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPortalPassageTree;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterIgniteFrame;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAnchorSupport;
import com.hunterbuddy.behavior.mc.inventory.InventoryLayout;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterHoldOnSupport;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.world.PlaceBlock;
import com.hunterbuddy.behavior.nodes.recovery.Retry;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.recovery.RecordFailure;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.nodes.timing.WaitUntil;
import com.hunterbuddy.behavior.nodes.lifecycle.SetValue;
import com.hunterbuddy.behavior.nodes.recovery.Fail;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.trees.inventory.EquipmentTree;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public final class HunterPortalCheckTree {
    private static final int OBSIDIAN_SLOT = 6;
    private static final int TOOL_SLOT = 7;
    private static final int PLACE_TICKS = 100;
    private static final int STEP_TICKS = 200;
    private static final int FRAME_PASSES = 3;
    private static final int IGNITE_PASSES = 3;

    private HunterPortalCheckTree() {}

    public static Node enter(HunterCheckContext check) {
        return HunterPortalPassageTree.build(check, check.targetDimension());
    }

    public static Node frame(HunterCheckContext check) {
        var route = check.route();
        Key<BlockPos> key = new Key<>("hunter-frame-block", BlockPos.class, Scope.OWNER, false);
        var actions = new ArrayList<Node>();
        actions.add(EquipmentTree.prepareHeldKeepingHotbar(new InventoryLayout(route.world()), stack -> stack.is(Items.OBSIDIAN), OBSIDIAN_SLOT,
            route.outputs(), route.journal()));
        actions.add(supportUnlessSolid(check, approachSupport(check)));
        actions.add(bodyClearOfTheFrame(check));
        var placements = new ArrayList<Node>();
        for (BlockPos pos : check.portalState().site().frame()) {
            placements.add(onSupportOrLeft(check));
            placements.addAll(placeFrameBlock(check, key, pos));
        }
        actions.add(HunterHoldOnSupport.during(check, new Sequence("place-the-frame-blocks", placements.toArray(Node[]::new))));
        actions.add(new Condition("frame-complete", sensors -> frameComplete(check)));
        return new Retry(FRAME_PASSES, 0, new Sequence("place-frame-in-air", actions.toArray(Node[]::new)));
    }

    private static Node onSupportOrLeft(HunterCheckContext check) {
        return new Selector("on-the-support-or-left-it",
            new Condition("feet-on-the-support", sensors -> HunterHoldOnSupport.onSupport(check)),
            new Fail(FailureCode.NO_OPTION, "left the support: no frame click from below"));
    }

    private static Node bodyClearOfTheFrame(HunterCheckContext check) {
        return new Selector("body-clear-of-the-frame",
            new Condition("body-does-not-touch-the-frame", sensors -> bodyClear(check, sensors)),
            new Sequence("recentre-then-check-the-body", walkOntoClearCell(check),
                new Condition("body-does-not-touch-the-frame-after-the-walk", sensors -> bodyClear(check, sensors))),
            new Fail(FailureCode.NO_OPTION, "recentring-failed: the body still touches the frame"));
    }

    private static Node walkOntoClearCell(HunterCheckContext check) {
        return new Deferred("recentre-onto-a-clear-cell", () -> {
            BlockPos target = clearStandCell(check);
            if (target == null) return new Fail(FailureCode.NO_OPTION, "no-standing-cell-clear-of-the-frame");
            return new Sequence("walk-onto-the-clear-cell",
                new InventoryMilestone("note-recentring", ctx -> check.route().runtime().log("FRAME_BODY_RECENTRE check=" + check.id()
                    + " from=" + check.route().world().feet().toShortString() + " to=" + target.toShortString())),
                new Timeout(PLACE_TICKS, new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT,
                    new HunterStepOnto(check, () -> target, false, HunterPortalSite.CENTRING_REACH, true))));
        });
    }

    private static Node rebuildOrExplain(HunterCheckContext check) {
        return new Selector("rebuild-or-explain",
            new RecordFailure(HunterRunState.failureKey(), new Timeout(STEP_TICKS, frame(check))),
            new Sequence("explain-the-rebuild-failure",
                new InventoryMilestone("log-rebuild-failure", ctx -> check.route().runtime().log("IGNITE_REBUILD_FAILED check=" + check.id()
                    + " reason=" + check.route().runState().failure(ctx))),
                new Fail(FailureCode.NO_OPTION, "frame rebuild failed: see IGNITE_REBUILD_FAILED")));
    }

    private static void noteIgniteTerms(HunterCheckContext check, Sensors sensors) {
        var world = check.route().world();
        var frame = check.portalState().site().frame();
        long inWorld = frame.stream().filter(pos -> world.state(pos).is(Blocks.OBSIDIAN)).count();
        check.route().runtime().log("IGNITE_FRAME check=" + check.id() + " frameInWorld=" + inWorld + "/" + frame.size() + " placed=" + check.portalState().placed().size()
            + " support=" + HunterAnchorSupport.solidSupport(world, approachSupport(check).above()) + " bodyClear=" + bodyClear(check, sensors) + " standCell=" + (clearStandCell(check) != null));
    }

    private static boolean bodyClear(HunterCheckContext check, Sensors sensors) {
        return !check.portalState().site().bodyOverlaps(sensors.x(), sensors.y(), sensors.z());
    }

    private static boolean standable(WorldReader world, BlockPos cell) {
        return HunterPortalGeometry.supported(world, cell) && HunterPortalSite.air(world, cell) && HunterPortalSite.air(world, cell.above());
    }

    private static BlockPos clearStandCell(HunterCheckContext check) {
        var world = check.route().world();
        return check.portalState().site().clearStandCell(world.feet(), cell -> standable(world, cell));
    }

    private static BlockPos approachSupport(HunterCheckContext check) {
        return check.portalState().site().stand().relative(check.portalState().site().front().getOpposite()).below();
    }

    private static boolean frameComplete(HunterCheckContext check) {
        return check.frameInWorld()
            && HunterAnchorSupport.solidSupport(check.route().world(), approachSupport(check).above());
    }

    private static List<Node> placeFrameBlock(HunterCheckContext check, Key<BlockPos> key, BlockPos pos) {
        var route = check.route();
        return List.of(new SetValue<>(key, ctx -> pos),
            new Timeout(PLACE_TICKS, new WithLease(Set.of(Resource.SLOT, Resource.LOOK, Resource.INTERACT), LeasePolicy.WAIT,
                PlaceBlock.againstAir(key, stack -> stack.is(Items.OBSIDIAN), route.world(), route.outputs()))),
            new HunterNotePlacedBlock(check, pos));
    }

    private static Node support(HunterCheckContext check, BlockPos pos) {
        Key<BlockPos> key = new Key<>("hunter-portal-support", BlockPos.class, Scope.OWNER, false);
        return new Sequence("place-aerial-support", new SetValue<>(key, ctx -> pos),
            new Timeout(PLACE_TICKS, new WithLease(Set.of(Resource.SLOT, Resource.LOOK, Resource.INTERACT), LeasePolicy.WAIT,
                PlaceBlock.boxAgainstAir(key, stack -> stack.is(Items.OBSIDIAN), check.route().world(), check.route().outputs()))),
            new HunterNotePlacedBlock(check, pos));
    }

    private static Node supportUnlessSolid(HunterCheckContext check, BlockPos pos) {
        return new Selector("solid-ground-or-placed-support",
            new Condition("approach-support-is-solid", sensors -> HunterAnchorSupport.solidSupport(check.route().world(), pos.above())),
            support(check, pos));
    }

    public static Node ignite(HunterCheckContext check) {
        return new Sequence("check-interior-then-light", new HunterCheckInterior(check), new Retry(IGNITE_PASSES, 0, new Sequence("complete-frame-and-light",
            new InventoryMilestone("note-ignite-frame-terms", ctx -> noteIgniteTerms(check, ctx.sensors())),
            new Selector("frame-whole-or-rebuilt", new Condition("frame-in-world", sensors -> frameComplete(check)),
                new WaitUntil(new Condition("frame-reaches-the-world", sensors -> frameComplete(check)), PLACE_TICKS),
                new Deferred("rebuild-frame", () -> rebuildOrExplain(check))),
            EquipmentTree.prepareHeldKeepingHotbar(new InventoryLayout(check.route().world()),
                stack -> stack.is(Items.FLINT_AND_STEEL) && !stack.nextDamageWillBreak(), TOOL_SLOT, check.route().outputs(), check.route().journal()),
            new WithLease(Set.of(Resource.SLOT, Resource.LOOK, Resource.INTERACT), LeasePolicy.WAIT, new HunterIgniteFrame(check)))));
    }
}
