package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.Scope;
import com.hunterbuddy.behavior.farmer.MissionJournal;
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
import com.hunterbuddy.behavior.nodes.While;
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

    public static Node build(HunterCheckContext check) {
        int step = check.route.settings.integer("portal-stage-seconds") * 20;
        int cleanup = check.route.settings.integer("portal-cleanup-seconds") * 20;
        int budget = 13 * step + cleanup;
        return new Timeout(budget, new RepeatUntil("check-finished", check::finished, 64, new ReactiveSelector("portal-check",
            guard("check-failed", check::failed, fallback("ABORT",
                new Sequence("abort", new HunterBeginStage(check, "ABORT"), new HunterAbortCheck(check),
                    new HunterBeginStage(check, "PERSIST"), new Timeout(step, new HunterPersistCheck(check))), new HunterMarkPersistFailed(check))),
            guard("ready-to-persist", check::readyToPersist, fallback("PERSIST",
                new Sequence("persist", new HunterBeginStage(check, "PERSIST"), new Timeout(step, new HunterPersistCheck(check))), new HunterMarkPersistFailed(check))),
            guard("own-frame-to-recover", check::ownFrameToRecover, fallback("CLEANUP",
                new Sequence("cleanup-stage", new HunterBeginStage(check, "CLEANUP"), new Deferred("cleanup", () -> new Timeout(cleanup, cleanup(check)))),
                new HunterMarkCheckFailed(check, "CLEANUP", HunterCheckRecord.Result.ABORTED))),
            guard("survey-done", check::surveyDone, fallback("RETURN",
                new Sequence("return", new HunterBeginStage(check, "RETURN"), new Timeout(step, HunterPortalPassageTree.build(check, HunterDimension.NETHER))),
                new HunterMarkCheckFailed(check, "RETURN", HunterCheckRecord.Result.FAILED_RETURN))),
            guard("arrival-classified", check::arrivalClassified, fallback("OBSERVE_CLASSIFY", new Timeout(step, new HunterSurveyArrival(check)),
                new HunterMarkCheckFailed(check, "OBSERVE_CLASSIFY", HunterCheckRecord.Result.ABORTED))),
            guard("destination-loaded", check::destinationLoaded, fallback("OBSERVE_CLASSIFY",
                new Sequence("observe-classify", new HunterBeginStage(check, "OBSERVE_CLASSIFY"), new Timeout(step, new HunterClassifyArrival(check))),
                new HunterMarkCheckFailed(check, "OBSERVE_CLASSIFY", HunterCheckRecord.Result.ABORTED))),
            guard("in-destination", check::inDestination, fallback("DESTINATION_LOAD",
                new Sequence("destination-load", new HunterBeginStage(check, "DESTINATION_LOAD"), new Timeout(step, new HunterLoadDestination(check))),
                new HunterMarkCheckFailed(check, "DESTINATION_LOAD", HunterCheckRecord.Result.ABORTED))),
            guard("source-portal-lit", check::sourcePortalLit, fallback("ENTER",
                new Sequence("enter-stage", new HunterBeginStage(check, "ENTER"), new Timeout(step, enter(check))),
                new HunterMarkCheckFailed(check, "ENTER", HunterCheckRecord.Result.ABORTED))),
            guard("frame-complete", check::frameComplete, fallback("IGNITE",
                new Sequence("ignite-stage", new HunterBeginStage(check, "IGNITE"), new Timeout(step, ignite(check))),
                new HunterMarkCheckFailed(check, "IGNITE", HunterCheckRecord.Result.FAILED_PLACEMENT))),
            guard("frame-site-reached", check::frameSiteReached, fallback("BUILD",
                new Sequence("build-stage", new HunterBeginStage(check, "BUILD"), new Deferred("build", () -> new Timeout(step, frame(check)))),
                new HunterMarkCheckFailed(check, "BUILD", HunterCheckRecord.Result.FAILED_PLACEMENT))),
            guard("at-check-area", check::atCheckArea, fallback("SITE_CHECK",
                new Sequence("site-check", new HunterBeginStage(check, "SITE_CHECK"),
                    new While(new Condition("no-nearby-player", sensors -> check.noNearbyPlayer()), siteSelection(check, step))),
                new HunterMarkCheckFailed(check, "SITE_CHECK", HunterCheckRecord.Result.ABORTED))),
            guard("check-area-not-reached", () -> true, fallback("NAVIGATE",
                new Sequence("navigate", new HunterBeginStage(check, "NAVIGATE"), new Timeout(step, new Sequence("navigate-and-note-check-area",
                    HunterTravel.build(check.route, () -> check.nether.block(), false), new HunterNoteCheckArea(check)))),
                new HunterMarkCheckFailed(check, "NAVIGATE", HunterCheckRecord.Result.ABORTED))))));
    }

    static Node fallback(String stage, Node branch, Node leaf) {
        return new Selector("fallback(" + stage + ")", new RecordFailure(HunterCheckContext.CHECK_FAILURE, branch), leaf);
    }

    private static Node guard(String name, BooleanSupplier fact, Node child) { return new Guard(new Condition(name, sensors -> fact.getAsBoolean()), child); }

    private static Node siteSelection(HunterCheckContext check, int step) {
        return new RepeatUntil("site-ready", check::siteReady, 8, new ReactiveSelector("site-selection",
            guard("frame-site-chosen", check::frameSiteChosen, fallback("SITE_CHECK", new Timeout(step, new Sequence("reach-frame-site",
                new Deferred("frame-site-stand", () -> GroundTravel.withoutBreaking(check.site.stand(), check.route.baritone, check.route.outputs)), new HunterNoteSiteReached(check))),
                new HunterMarkCheckFailed(check, "SITE_CHECK", HunterCheckRecord.Result.ABORTED))),
            guard("portals-scanned", check::portalsScanned, fallback("SITE_CHECK", new Timeout(step, chooseFrameSite(check)),
                new HunterMarkCheckFailed(check, "SITE_CHECK", HunterCheckRecord.Result.ABORTED))),
            guard("portals-not-scanned", () -> true, fallback("SITE_CHECK", new Timeout(step, new HunterScanExistingPortals(check)),
                new HunterMarkCheckFailed(check, "SITE_CHECK", HunterCheckRecord.Result.ABORTED)))));
    }

    private static Node chooseFrameSite(HunterCheckContext check) {
        return new Selector("choose-frame-site", new HunterFindFrameSite(check, false),
            new Sequence("frame-with-corners", new Condition("obsidian-for-corner-frame", sensors -> check.obsidianForCornerFrame()), new HunterFindFrameSite(check, true)),
            new HunterRefuseCheck(check, () -> "fourteen obsidian plus reserve required for a frame without a wall")).propagateFailures();
    }

    private static Node enter(HunterCheckContext check) {
        return new Sequence("enter", new HunterEvaluateEntry(check),
            new Selector("entry-permission", new Condition("entry-allowed", sensors -> check.entryAllowed()), new HunterRefuseCheck(check, () -> check.entryRefusal)).propagateFailures(),
            HunterPortalPassageTree.build(check, HunterDimension.OVERWORLD));
    }

    private static Node frame(HunterCheckContext check) {
        var route = check.route;
        Key<BlockPos> key = new Key<>("hunter-frame-block", BlockPos.class, Scope.OWNER, false);
        var actions = new ArrayList<Node>();
        actions.add(new HunterCountObsidian(check));
        actions.add(EquipmentTree.prepareHeld(new InventoryLayout(route.world), stack -> stack.isOf(Items.OBSIDIAN), 6, route.outputs, new MissionJournal(1)));
        for (BlockPos pos : check.site.frame()) {
            if (check.placed.contains(pos)) continue;
            actions.add(new SetValue<>(key, ctx -> pos));
            actions.add(new Timeout(100, new WithLease(Set.of(Resource.SLOT, Resource.LOOK, Resource.INTERACT), LeasePolicy.WAIT,
                new PlaceBlock(key, stack -> stack.isOf(Items.OBSIDIAN), true, route.world, route.outputs))));
            actions.add(new HunterNotePlacedBlock(check, pos));
        }
        return new Sequence("build", actions.toArray(Node[]::new));
    }

    private static Node ignite(HunterCheckContext check) {
        return new Sequence("ignite", EquipmentTree.prepareHeld(new InventoryLayout(check.route.world),
            stack -> stack.isOf(Items.FLINT_AND_STEEL) && !stack.willBreakNextUse(), 7, check.route.outputs, new MissionJournal(1)),
            new WithLease(Set.of(Resource.SLOT, Resource.LOOK, Resource.INTERACT), LeasePolicy.WAIT, new HunterIgniteFrame(check)));
    }

    private static Node cleanup(HunterCheckContext check) {
        var route = check.route;
        var actions = new ArrayList<Node>();
        actions.add(GroundTravel.withoutBreaking(check.site.stand(), route.baritone, route.outputs));
        actions.add(EquipmentTree.prepareHeld(new InventoryLayout(route.world), stack -> stack.isIn(ItemTags.PICKAXES)
            && stack.isSuitableFor(Blocks.OBSIDIAN.getDefaultState()) && stack.getMaxDamage() - stack.getDamage() > 10, 5, route.outputs, new MissionJournal(1)));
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
