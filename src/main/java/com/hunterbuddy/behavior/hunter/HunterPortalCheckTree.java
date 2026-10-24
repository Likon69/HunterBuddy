package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.Scope;
import com.hunterbuddy.behavior.mc.InventoryLayout;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Fail;
import com.hunterbuddy.behavior.nodes.PlaceBlock;
import com.hunterbuddy.behavior.nodes.RecordFailure;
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
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public final class HunterPortalCheckTree {
    private HunterPortalCheckTree() {}

    static Node fallback(String stage, Node branch, Node leaf) {
        return new Selector("fallback(" + stage + ")", new RecordFailure(HunterCheckContext.CHECK_FAILURE, branch), leaf);
    }

    static Node enter(HunterCheckContext check) {
        return HunterPortalPassageTree.build(check, check.targetDimension);
    }

    static Node frame(HunterCheckContext check) {
        var route = check.route;
        Key<BlockPos> key = new Key<>("hunter-frame-block", BlockPos.class, Scope.OWNER, false);
        var actions = new ArrayList<Node>();
        actions.add(EquipmentTree.prepareHeld(new InventoryLayout(route.world), stack -> stack.isOf(Items.OBSIDIAN), 6, route.outputs, route.journal));
        actions.add(support(check, check.site.stand().offset(check.site.front().getOpposite()).down()));
        for (BlockPos pos : check.site.frame()) {
            if (check.placed.contains(pos)) continue;
            actions.add(new SetValue<>(key, ctx -> pos));
            actions.add(new Timeout(100, new WithLease(Set.of(Resource.SLOT, Resource.LOOK, Resource.INTERACT), LeasePolicy.WAIT,
                PlaceBlock.againstAir(key, stack -> stack.isOf(Items.OBSIDIAN), route.world, route.outputs))));
            actions.add(new HunterNotePlacedBlock(check, pos));
        }
        return new Sequence("place-frame-in-air", actions.toArray(Node[]::new));
    }

    static Node connect(HunterCheckContext check) {
        if (!HunterAirCrossing.acceptedAnchor(check.platform, check.stand, check.normal)) {
            return new Fail(FailureCode.REFUSED, "portal anchor is outside the connection zone");
        }
        List<BlockPos> path = connection(check.platform, check.stand, check.normal);
        if (path.isEmpty()) return new Succeed();
        var actions = new ArrayList<Node>();
        for (BlockPos pos : path) {
            actions.add(new Selector("existing-support-or-short-connection",
                new Condition("dry-solid-connection-support", sensors -> HunterAirDrop.solidStand(check.route.world, pos.up())),
                new Sequence("place-short-connection",
                    new Condition("connection-walk-clear", sensors -> HunterPortalSite.air(check.route.world, pos.up())
                        && HunterPortalSite.air(check.route.world, pos.up(2)) && HunterPortalSite.air(check.route.world, pos.up(3))
                        && HunterPortalSite.dry(check.route.world, pos.up())),
                    HunterBoxTree.obsidianReady(check.route), support(check, pos))));
        }
        for (BlockPos pos : path) {
            actions.add(new Timeout(200, new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT,
                new HunterStepOnto(check, () -> pos.up()))));
        }
        return new Sequence("short-connection-to-opening", actions.toArray(Node[]::new));
    }

    static List<BlockPos> connection(BlockPos anchor, BlockPos stand, Direction normal) {
        if (!HunterAirCrossing.acceptedAnchor(anchor, stand, normal)) throw new IllegalArgumentException("portal anchor is outside the connection zone");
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
            new Timeout(100, new WithLease(Set.of(Resource.SLOT, Resource.LOOK, Resource.INTERACT), LeasePolicy.WAIT,
                PlaceBlock.boxAgainstAir(key, stack -> stack.isOf(Items.OBSIDIAN), check.route.world, check.route.outputs))),
            new HunterNotePlacedBlock(check, pos));
    }

    static Node ignite(HunterCheckContext check) {
        return new Sequence("ignite", EquipmentTree.prepareHeld(new InventoryLayout(check.route.world),
            stack -> stack.isOf(Items.FLINT_AND_STEEL) && !stack.willBreakNextUse(), 7, check.route.outputs, check.route.journal),
            new WithLease(Set.of(Resource.SLOT, Resource.LOOK, Resource.INTERACT), LeasePolicy.WAIT, new HunterIgniteFrame(check)));
    }
}
