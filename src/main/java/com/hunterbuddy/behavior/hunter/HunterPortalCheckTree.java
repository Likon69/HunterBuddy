package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.Scope;
import com.hunterbuddy.behavior.mc.InventoryLayout;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Fail;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.PlaceBlock;
import com.hunterbuddy.behavior.nodes.Retry;
import com.hunterbuddy.behavior.nodes.Selector;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.SetValue;
import com.hunterbuddy.behavior.nodes.Succeed;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.nodes.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.trees.EquipmentTree;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.block.Blocks;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public final class HunterPortalCheckTree {
    private static final int OBSIDIAN_SLOT = 6;
    private static final int TOOL_SLOT = 7;
    private static final int PLACE_TICKS = 100;
    private static final int STEP_TICKS = 200;
    private static final int WALK_CLEAR_HEIGHT = 3;
    private static final int FRAME_PASSES = 3;
    private static final int IGNITE_PASSES = 3;

    private HunterPortalCheckTree() {}

    static Node enter(HunterCheckContext check) {
        return HunterPortalPassageTree.build(check, check.targetDimension);
    }

    static Node frame(HunterCheckContext check) {
        var route = check.route;
        Key<BlockPos> key = new Key<>("hunter-frame-block", BlockPos.class, Scope.OWNER, false);
        var actions = new ArrayList<Node>();
        actions.add(EquipmentTree.prepareHeld(new InventoryLayout(route.world), stack -> stack.isOf(Items.OBSIDIAN), OBSIDIAN_SLOT, route.outputs, route.journal));
        actions.add(support(check, check.site.stand().offset(check.site.front().getOpposite()).down()));
        for (BlockPos pos : check.site.frame()) {
            actions.addAll(placeFrameBlock(check, key, pos));
        }
        actions.add(new Condition("frame-complete", sensors -> frameComplete(check)));
        return new Retry(FRAME_PASSES, 0, new Sequence("place-frame-in-air", actions.toArray(Node[]::new)));
    }

    private static boolean frameComplete(HunterCheckContext check) {
        return check.site.frame().stream().allMatch(pos -> check.route.world.state(pos).isOf(Blocks.OBSIDIAN));
    }

    private static List<Node> placeFrameBlock(HunterCheckContext check, Key<BlockPos> key, BlockPos pos) {
        var route = check.route;
        return List.of(new SetValue<>(key, ctx -> pos),
            new Timeout(PLACE_TICKS, new WithLease(Set.of(Resource.SLOT, Resource.LOOK, Resource.INTERACT), LeasePolicy.WAIT,
                PlaceBlock.againstAir(key, stack -> stack.isOf(Items.OBSIDIAN), route.world, route.outputs))),
            new HunterNotePlacedBlock(check, pos));
    }

    static Node connect(HunterCheckContext check) {
        if (!check.anchorOnPortalNormal()) return new Fail(FailureCode.REFUSED, "portal anchor is outside the connection zone");
        List<BlockPos> path = connection(check.platform.cell(), check.reused.stand(), check.reused.normal());
        if (path.isEmpty()) return new Succeed();
        var actions = new ArrayList<Node>();
        for (BlockPos pos : path) actions.add(supportOrPlace(check, pos));
        for (BlockPos pos : path) actions.add(stepOnto(check, pos));
        return new Sequence("short-connection-to-opening", actions.toArray(Node[]::new));
    }

    private static Node supportOrPlace(HunterCheckContext check, BlockPos pos) {
        return new Selector("existing-support-or-short-connection",
            new Condition("dry-solid-connection-support", sensors -> HunterAnchorSupport.solidStand(check.route.world, pos.up())),
            new Sequence("place-short-connection",
                new Condition("connection-walk-clear", sensors -> walkClear(check, pos)),
                HunterBoxTree.obsidianReady(check.route), support(check, pos)));
    }

    private static boolean walkClear(HunterCheckContext check, BlockPos pos) {
        var world = check.route.world;
        return HunterPortalSite.air(world, pos.up()) && HunterPortalSite.air(world, pos.up(2)) && HunterPortalSite.air(world, pos.up(WALK_CLEAR_HEIGHT))
            && HunterPortalSite.dry(world, pos.up());
    }

    private static Node stepOnto(HunterCheckContext check, BlockPos pos) {
        return new Timeout(STEP_TICKS, new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT,
            new HunterStepOnto(check, () -> pos.up())));
    }

    static List<BlockPos> connection(BlockPos anchor, BlockPos stand, Direction normal) {
        if (!HunterPortalGeometry.acceptedAnchor(anchor, stand, normal)) throw new IllegalArgumentException("portal anchor is outside the connection zone");
        var path = new ArrayList<BlockPos>();
        BlockPos cell = anchor;
        int forward = (anchor.getX() - stand.getX()) * normal.getOffsetX() + (anchor.getZ() - stand.getZ()) * normal.getOffsetZ();
        for (int i = 0; i < forward; i++) {
            cell = cell.offset(normal.getOpposite());
            path.add(cell);
        }
        if (!cell.equals(stand.down())) path.add(stand.down());
        return List.copyOf(path);
    }

    private static Node support(HunterCheckContext check, BlockPos pos) {
        Key<BlockPos> key = new Key<>("hunter-portal-support", BlockPos.class, Scope.OWNER, false);
        return new Sequence("place-aerial-support", new SetValue<>(key, ctx -> pos),
            new Timeout(PLACE_TICKS, new WithLease(Set.of(Resource.SLOT, Resource.LOOK, Resource.INTERACT), LeasePolicy.WAIT,
                PlaceBlock.boxAgainstAir(key, stack -> stack.isOf(Items.OBSIDIAN), check.route.world, check.route.outputs))),
            new HunterNotePlacedBlock(check, pos));
    }

    static Node ignite(HunterCheckContext check) {
        return new Retry(IGNITE_PASSES, 0, new Sequence("complete-frame-and-light",
            new Selector("frame-whole-or-rebuilt", new Condition("frame-in-world", sensors -> frameComplete(check)),
                new Deferred("rebuild-frame", () -> new Timeout(STEP_TICKS, frame(check)))),
            EquipmentTree.prepareHeld(new InventoryLayout(check.route.world),
                stack -> stack.isOf(Items.FLINT_AND_STEEL) && !stack.willBreakNextUse(), TOOL_SLOT, check.route.outputs, check.route.journal),
            new WithLease(Set.of(Resource.SLOT, Resource.LOOK, Resource.INTERACT), LeasePolicy.WAIT, new HunterIgniteFrame(check))));
    }
}
