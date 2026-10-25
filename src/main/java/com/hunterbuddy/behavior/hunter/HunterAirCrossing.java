package com.hunterbuddy.behavior.hunter;

import static com.hunterbuddy.behavior.hunter.HunterCrossingFailures.shiftOrAbort;
import static com.hunterbuddy.behavior.hunter.HunterTreeKit.checkFallback;
import static com.hunterbuddy.behavior.hunter.HunterTreeKit.guard;

import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.Scope;
import com.hunterbuddy.behavior.mc.InventoryLayout;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.Fail;
import com.hunterbuddy.behavior.nodes.Guard;
import com.hunterbuddy.behavior.nodes.Parallel;
import com.hunterbuddy.behavior.nodes.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.RepeatUntil;
import com.hunterbuddy.behavior.nodes.RestartPolicy;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.SetValue;
import com.hunterbuddy.behavior.nodes.Succeed;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.nodes.WaitUntil;
import com.hunterbuddy.behavior.trees.EquipmentTree;
import com.hunterbuddy.behavior.trees.GroundTravel;
import com.hunterbuddy.util.GliderSwap;
import net.minecraft.util.math.BlockPos;

final class HunterAirCrossing {
    static final int CROSSING_STAGES = 10;
    static final int STAGE_REPEATS = 64;
    private static final int CHEST_SLOT = 7;
    private static final int PORTAL_WALK_TICKS = 600;
    private static final int INVENTORY_WAIT_TICKS = 600;
    private static final int PENDING_WAIT_TICKS = HunterPendingCells.PENDING_TICKS;

    private HunterAirCrossing() {}

    static Node build(HunterCheckContext check, int step, HunterCheckRecord.Result failure) {
        HunterCrossingDropSite site = new HunterCrossingDropSite(check);
        return new Timeout(CROSSING_STAGES * step, new RepeatUntil("air-approach-finished", check::airApproachFinished, STAGE_REPEATS,
            new ReactiveSelector("air-crossing",
                standAtReusedOpening(check),
                findFrameSite(check, step, failure),
                readSeenPortal(check, step, failure),
                standOnGroundAtNewSite(check, site, failure),
                anchorAtCrossingPoint(check, site, failure),
                chooseTarget(check, step, failure),
                navigateToCrossingPoint(check, site, step, failure))));
    }

    private static Node standAtReusedOpening(HunterCheckContext check) {
        return guard("reused-platform-standing", check::reusedPlatformStanding,
            checkFallback("STAND", new Sequence("walk-to-existing-opening",
                new HunterBeginStage(check, "STAND"),
                new Deferred("walk-to-portal-stand", () -> walkToPortalStand(check)),
                new HunterNoteStandReached(check)), new HunterAbandonReusedPortal(check)));
    }

    private static Node walkToPortalStand(HunterCheckContext check) {
        BlockPos stand = check.reused.stand();
        if (stand == null) return new Fail(FailureCode.UNREACHABLE, "reused portal opening was not read");
        return new Timeout(PORTAL_WALK_TICKS, new ReactiveSelector("walk-to-opening-or-touch-portal",
            guard("inside-reused-portal", check::insideReusedPortal, new Succeed()),
            guard("stand-not-reached", () -> true, GroundTravel.placingWithoutBreaking(stand, check.route.baritone, check.route.outputs))));
    }

    private static Node findFrameSite(HunterCheckContext check, int step, HunterCheckRecord.Result failure) {
        return guard("platform-standing", check::freePlatformStanding,
            checkFallback("SITE_CHECK", new Sequence("find-aerial-frame-site",
                new HunterBeginStage(check, "SITE_CHECK"), awaitPlacedCells(check), new Timeout(step, new HunterFindAerialSite(check)),
                new HunterNoteSiteReached(check)), shiftOrAbort(check, "SITE_CHECK", failure)));
    }

    private static Node awaitPlacedCells(HunterCheckContext check) {
        return new WaitUntil(new Condition("no-obsidian-pending", sensors -> !check.route.pendingCells.anyPending(check.route.clockTick)), PENDING_WAIT_TICKS);
    }

    private static Node readSeenPortal(HunterCheckContext check, int step, HunterCheckRecord.Result failure) {
        return guard("seen-portal-readable", check::seenPortalReadable,
            checkFallback("READ", new Timeout(step, new HunterReadSeenPortal(check)), shiftOrAbort(check, "READ", failure)));
    }

    private static Node standOnGroundAtNewSite(HunterCheckContext check, HunterCrossingDropSite site, HunterCheckRecord.Result failure) {
        Key<BlockPos> ground = new Key<>("hunter-ground-platform", BlockPos.class, Scope.OWNER, false);
        return new Guard(new Condition("standing-on-dry-ground-at-new-site", check::groundedAtNewSite),
            checkFallback("PLATFORM", new Sequence("note-ground-as-platform",
                new HunterBeginStage(check, "PLATFORM"), new SetValue<>(ground, ctx -> check.route.world.feet().down()), site.noteAnchor().apply(ground)),
                shiftOrAbort(check, "PLATFORM", failure)));
    }

    private static Node anchorAtCrossingPoint(HunterCheckContext check, HunterCrossingDropSite site, HunterCheckRecord.Result failure) {
        return guard("at-crossing-point", check::readyToAnchor,
            checkFallback("PLATFORM", new Sequence("anchor-crossing-in-air",
                new HunterBeginStage(check, "PLATFORM"), HunterAirAnchorTree.build(check.route, check.drop, site)),
                shiftOrAbort(check, "PLATFORM", failure)));
    }

    private static Node chooseTarget(HunterCheckContext check, int step, HunterCheckRecord.Result failure) {
        return guard("target-unchosen", check::targetUnchosen,
            checkFallback("CHOOSE", new Sequence("choose-air-crossing",
                new HunterBeginStage(check, "CHOOSE"), new Timeout(step, HunterTreeKit.steadyFlight(check.route, new HunterChooseCrossingTarget(check)))),
                shiftOrAbort(check, "CHOOSE", failure)));
    }

    private static Node navigateToCrossingPoint(HunterCheckContext check, HunterCrossingDropSite site, int step, HunterCheckRecord.Result failure) {
        return guard("crossing-point-not-reached", () -> true,
            checkFallback("NAVIGATE", new Sequence("navigate-crossing-in-air",
                new HunterBeginStage(check, "NAVIGATE"), HunterAirDropTree.restoreElytraFlight(check.route, check.drop),
                new Timeout(step, reachAirPoint(check, site, failure))),
                shiftOrAbort(check, "NAVIGATE", failure)));
    }

    private static Node reachAirPoint(HunterCheckContext check, HunterCrossingDropSite site, HunterCheckRecord.Result failure) {
        HunterAirLeg leg = new HunterAirLeg(new HunterAirApproach(check.route, check.aim::target), new HunterWatchAirFlight(check.route), site::cutReady);
        return new Sequence("reach-air-crossing-point",
            new HunterAimAirApproach(leg.approach()),
            HunterTreeKit.steadyFlight(check.route, holdChestPieceWhenInventoryFree(check)),
            new ReactiveSelector("fly-to-air-point",
                new Guard(new Condition("predicted-anchor-ready", site::cutReady),
                    checkFallback("ARRIVAL", new HunterNoteCheckArea(check), HunterCrossingFailures.fail(check, "ARRIVAL", failure))),
                new Guard(new Condition("crossing-target-without-cut", leg::passedWithoutCut), abandonPassedTarget(check, leg, failure)),
                new Guard(new Condition("fly-to-crossing", leg::flying), flyAndPredictDrop(check, leg, failure))));
    }

    private static Node holdChestPieceWhenInventoryFree(HunterCheckContext check) {
        return new Sequence("await-inventory-then-hold-chest-piece",
            new WaitUntil(new Condition("player-inventory-available", sensors -> check.route.outputs.inventory().playerClaimable()), INVENTORY_WAIT_TICKS),
            EquipmentTree.prepareHeld(new InventoryLayout(check.route.world),
                stack -> GliderSwap.isChestPiece(stack) && !stack.willBreakNextUse(), CHEST_SLOT, check.route.outputs, check.route.journal));
    }

    private static Node abandonPassedTarget(HunterCheckContext check, HunterAirLeg leg, HunterCheckRecord.Result failure) {
        return checkFallback("NAVIGATE", new HunterPassedWithoutCut(check, leg), shiftOrAbort(check, "NAVIGATE", failure));
    }

    private static Node flyAndPredictDrop(HunterCheckContext check, HunterAirLeg leg, HunterCheckRecord.Result failure) {
        return checkFallback("NAVIGATE", new Parallel("fly-and-predict-portal-drop", ParallelPolicy.ALL, RestartPolicy.ONCE,
            HunterTravelTree.airborne(check.route, leg.approach()), leg.watch(), new HunterAimPortalDrop(check)),
            shiftOrAbort(check, "NAVIGATE", failure));
    }
}
