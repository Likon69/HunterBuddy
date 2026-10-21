package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.Scope;
import com.hunterbuddy.behavior.mc.InventoryLayout;
import com.hunterbuddy.behavior.nodes.BreakBlock;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.Guard;
import com.hunterbuddy.behavior.nodes.PlaceBlock;
import com.hunterbuddy.behavior.nodes.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.RecordFailure;
import com.hunterbuddy.behavior.nodes.RepeatUntil;
import com.hunterbuddy.behavior.nodes.Selector;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.SetValue;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.nodes.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.trees.EquipmentTree;
import com.hunterbuddy.behavior.trees.GroundTravel;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.block.Blocks;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.math.BlockPos;

public final class HunterPortalCheckTree {
    private HunterPortalCheckTree() {}


    static Node fallback(String stage, Node branch, Node leaf) {
        return new Selector("fallback(" + stage + ")", new RecordFailure(HunterCheckContext.CHECK_FAILURE, branch), leaf);
    }

    private static Node guard(String name, BooleanSupplier fact, Node child) { return new Guard(new Condition(name, sensors -> fact.getAsBoolean()), child); }

    static Node siteSelection(HunterCheckContext check, int step) {
        return new RepeatUntil("site-ready", check::siteReady, 8, new ReactiveSelector("site-selection",
            guard("frame-site-chosen", check::frameSiteChosen, fallback("SITE_CHECK", new Timeout(step, new Sequence("reach-frame-site",
                new Deferred("frame-site-stand", () -> GroundTravel.withoutBreaking(check.site.stand(), check.route.baritone, check.route.outputs)), new HunterNoteSiteReached(check))),
                new HunterMarkCheckFailed(check, "SITE_CHECK", HunterCheckRecord.Result.ABORTED))),
            guard("portals-scanned", check::portalsScanned, fallback("SITE_CHECK", new Timeout(step, new HunterFindFreeZone(check)),
                new HunterMarkCheckFailed(check, "SITE_CHECK", HunterCheckRecord.Result.ABORTED))),
            guard("portals-not-scanned", () -> true, fallback("SITE_CHECK", new Timeout(step, new HunterScanExistingPortals(check)),
                new HunterMarkCheckFailed(check, "SITE_CHECK", HunterCheckRecord.Result.ABORTED)))));
    }

    static Node enter(HunterCheckContext check) {
        return HunterPortalPassageTree.build(check, check.targetDimension);
    }

    static Node frame(HunterCheckContext check) {
        var route = check.route;
        Key<BlockPos> key = new Key<>("hunter-frame-block", BlockPos.class, Scope.OWNER, false);
        var actions = new ArrayList<Node>();
        actions.add(new HunterCountObsidian(check));
        actions.add(EquipmentTree.prepareHeld(new InventoryLayout(route.world), stack -> stack.isOf(Items.OBSIDIAN), 6, route.outputs, route.journal));
        for (BlockPos pos : check.site.frame()) {
            if (check.placed.contains(pos)) continue;
            actions.add(new SetValue<>(key, ctx -> pos));
            actions.add(new Timeout(100, new WithLease(Set.of(Resource.SLOT, Resource.LOOK, Resource.INTERACT), LeasePolicy.WAIT,
                PlaceBlock.againstAir(key, stack -> stack.isOf(Items.OBSIDIAN), route.world, route.outputs))));
            actions.add(new HunterNotePlacedBlock(check, pos));
        }
        return new Sequence("place-frame-in-air", actions.toArray(Node[]::new));
    }

    static Node ignite(HunterCheckContext check) {
        return new Sequence("ignite", EquipmentTree.prepareHeld(new InventoryLayout(check.route.world),
            stack -> stack.isOf(Items.FLINT_AND_STEEL) && !stack.willBreakNextUse(), 7, check.route.outputs, check.route.journal),
            new WithLease(Set.of(Resource.SLOT, Resource.LOOK, Resource.INTERACT), LeasePolicy.WAIT, new HunterIgniteFrame(check)));
    }

    static Node cleanup(HunterCheckContext check) {
        var route = check.route;
        var actions = new ArrayList<Node>();
        actions.add(GroundTravel.withoutBreaking(check.site.stand(), route.baritone, route.outputs));
        actions.add(EquipmentTree.prepareHeld(new InventoryLayout(route.world), stack -> stack.isIn(ItemTags.PICKAXES)
            && stack.isSuitableFor(Blocks.OBSIDIAN.getDefaultState()) && stack.getMaxDamage() - stack.getDamage() > 10, 5, route.outputs, route.journal));
        Key<BlockPos> key = new Key<>("hunter-own-frame-break", BlockPos.class, Scope.OWNER, false);
        var blocks = new ArrayList<>(check.placed);
        Collections.reverse(blocks);
        for (BlockPos pos : blocks) {
            actions.add(new Condition("own-frame-block-unchanged", sensors -> check.ownFrameBlockUnchanged(pos)));
            actions.add(new SetValue<>(key, ctx -> pos));
            actions.add(new Timeout(300, new WithLease(Set.of(Resource.MINING, Resource.SLOT, Resource.LOOK), LeasePolicy.WAIT,
                new Sequence("mine-frame-block", new HunterHoldFrameTool(check, pos), new BreakBlock(key, false, route.world, route.outputs), new HunterReleaseFrameTool(check)))));
            actions.add(new HunterForgetFrameBlock(check, pos));
        }
        actions.add(new RepeatUntil("obsidian-restored", check::obsidianRestored, 64, new Sequence("collect-obsidian",
            new HunterFindObsidianDrop(check), new Deferred("obsidian-drop", () -> GroundTravel.withoutBreaking(check.dropTarget, route.baritone, route.outputs)))));
        actions.add(new HunterForgetSourcePortal(check));
        return new Sequence("cleanup", actions.toArray(Node[]::new));
    }
}
