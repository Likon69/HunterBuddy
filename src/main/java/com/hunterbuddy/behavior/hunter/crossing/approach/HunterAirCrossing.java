package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterBeginStage;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckRecord;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterNoteCheckArea;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterReadSeenPortal;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterReusedPortalTree;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterSeenPortalBudget;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAimAirApproach;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirAnchorTree;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirApproach;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterClimbRule;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirDropTree;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirLeg;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterWatchAirFlight;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterTravelTree;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterPendingCells;
import com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit;
import com.hunterbuddy.behavior.mc.inventory.InventoryLayout;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.flow.Parallel;
import com.hunterbuddy.behavior.nodes.flow.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.flow.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.recovery.RepeatUntil;
import com.hunterbuddy.behavior.nodes.recovery.RestartPolicy;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.SetValue;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.timing.WaitUntil;
import com.hunterbuddy.behavior.trees.inventory.EquipmentTree;
import com.hunterbuddy.util.GliderSwap;
import net.minecraft.util.math.BlockPos;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterRescuedCut;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.nodes.recovery.Fail;
import static com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingFailures.shiftOrAbort;
import static com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit.checkFallback;
import static com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit.guard;


public final class HunterAirCrossing {
    public static final int CROSSING_STAGES = 10;
    public static final int STAGE_REPEATS = 64;
    private static final int CHEST_SLOT = 7;
    private static final int PENDING_WAIT_TICKS = HunterPendingCells.PENDING_TICKS;
    private static final int CENTRE_WAIT_TICKS = 100;

    private HunterAirCrossing() {}

    public static Node build(HunterCheckContext check, int step, HunterCheckRecord.Result failure) {
        HunterCrossingDropSite site = new HunterCrossingDropSite(check);
        Timeout approach = new Timeout(HunterSeenPortalBudget.ticks(check, CROSSING_STAGES * step), new RepeatUntil("air-approach-finished", check::airApproachFinished, STAGE_REPEATS,
            new ReactiveSelector("air-crossing",
                HunterReusedPortalTree.build(check),
                findFrameSite(check, step, failure),
                readSeenPortal(check, step, failure),
                standOnGroundAtNewSite(check, site, failure),
                chooseTarget(check, step, failure),
                navigateToCrossingPoint(check, site, step, failure))));
        check.aim().trackApproachTicks(approach::remainingTicks);
        return approach;
    }

    private static Node findFrameSite(HunterCheckContext check, int step, HunterCheckRecord.Result failure) {
        return guard("platform-standing", check::freePlatformStanding,
            checkFallback("SITE_CHECK", new Sequence("find-aerial-frame-site",
                new HunterBeginStage(check, "SITE_CHECK"), awaitPlacedCells(check), HunterHoldOnSupport.during(check, awaitOnSupportAdoptingTheGround(check)),
                new Timeout(step, new HunterFindAerialSite(check)), new HunterNoteSiteReached(check)), shiftOrAbort(check, "SITE_CHECK", failure)));
    }

    private static Node awaitOnSupport(HunterCheckContext check) {
        return new WaitUntil(new Condition("feet-on-the-support-centred-on-ground", sensors -> HunterHoldOnSupport.mayContinue(
            HunterHoldOnSupport.onSupport(check), HunterHoldOnSupport.centred(check, sensors), check.platformWalk().airPlatform(),
            check.platformWalk().rolledBack(check.platform().cell(), sensors.setbacks()))), CENTRE_WAIT_TICKS);
    }

    private static Node awaitOnSupportAdoptingTheGround(HunterCheckContext check) {
        return new Parallel("await-support-adopting-the-ground", ParallelPolicy.MAIN, RestartPolicy.ONCE, awaitOnSupport(check), new HunterAdoptGroundSupport(check));
    }

    private static Node awaitPlacedCells(HunterCheckContext check) {
        return new WaitUntil(new Condition("no-obsidian-pending", sensors -> !check.route().pendingCells().anyPending(check.route().runState().clockTick())), PENDING_WAIT_TICKS);
    }

    private static Node readSeenPortal(HunterCheckContext check, int step, HunterCheckRecord.Result failure) {
        return guard("seen-portal-readable", check::seenPortalReadable,
            checkFallback("READ", new Timeout(step, new HunterReadSeenPortal(check)), shiftOrAbort(check, "READ", failure)));
    }

    private static Node standOnGroundAtNewSite(HunterCheckContext check, HunterCrossingDropSite site, HunterCheckRecord.Result failure) {
        Key<BlockPos> ground = new Key<>("hunter-ground-platform", BlockPos.class, Scope.OWNER, false);
        return new Guard(new Condition("standing-on-dry-ground-at-new-site", check::groundedAtNewSite),
            checkFallback("PLATFORM", new Sequence("note-ground-as-platform",
                new HunterBeginStage(check, "PLATFORM"), new HunterAwaitBaritoneRelease(), new HunterNoteGroundSite(check), new SetValue<>(ground, ctx -> check.route().world().feet().down()), site.noteAnchor().apply(ground)),
                shiftOrAbort(check, "PLATFORM", failure)));
    }

    private static Node anchorAtCrossingPoint(HunterCheckContext check, HunterCrossingDropSite site, HunterCheckRecord.Result failure) {
        return new Guard(new Condition("predicted-anchor-ready", site::cutReady),
            checkFallback("PLATFORM", new Sequence("anchor-crossing-in-air",
                new HunterNoteCheckArea(check), new HunterNoteCutRule(check), new HunterBeginStage(check, "PLATFORM"),
                HunterAirAnchorTree.build(check.route(), check.drop(), site)),
                new Sequence("note-air-pass-failed-then-shift", new HunterNoteAirPassFailed(check), shiftOrAbort(check, "PLATFORM", failure))))
            .stayWhile(new Condition("cut-committed-or-ready", sensors -> check.drop().cut() != null || site.cutReady(sensors)));
    }

    private static Node chooseTarget(HunterCheckContext check, int step, HunterCheckRecord.Result failure) {
        return guard("target-unchosen", check::targetUnchosen,
            checkFallback("CHOOSE", new Sequence("choose-air-crossing",
                new HunterBeginStage(check, "CHOOSE"), new Timeout(step, HunterTreeKit.steadyFlight(check.route(), new HunterChooseCrossingTarget(check)))),
                shiftOrAbort(check, "CHOOSE", failure)));
    }

    private static Node navigateToCrossingPoint(HunterCheckContext check, HunterCrossingDropSite site, int step, HunterCheckRecord.Result failure) {
        return guard("crossing-point-not-reached", () -> true,
            checkFallback("NAVIGATE", new Sequence("navigate-crossing-in-air",
                new HunterBeginStage(check, "NAVIGATE"), HunterAirDropTree.restoreElytraFlight(check.route(), check.drop()),
                new Timeout(step, reachAirPoint(check, site, failure))),
                shiftOrAbort(check, "NAVIGATE", failure)));
    }

    private static Node reachAirPoint(HunterCheckContext check, HunterCrossingDropSite site, HunterCheckRecord.Result failure) {
        HunterAirLeg leg = new HunterAirLeg(new HunterAirApproach(check.route(), check.aim()::target, new HunterClimbRule(check.route(), HunterChooseCrossingTarget.NETHER_MAX_Y)), new HunterWatchAirFlight(check.route(), check.aim()::shiftNumber), site::cutReady);
        return new Sequence("reach-air-crossing-point",
            new HunterAimAirApproach(leg.approach()),
            HunterTreeKit.steadyFlight(check.route(), holdChestPiece(check)),
            new ReactiveSelector("fly-to-air-point",
                new Guard(new Condition("rescue-limit-reached", sensors -> check.drop().rescues(check.aim().attemptNumber()) >= HunterRescuedCut.MAX_RESCUES),
                    checkFallback("NAVIGATE", new Sequence("give-up-after-repeated-rescues", new HunterNoteAirPassFailed(check),
                        new Fail(FailureCode.REFUSED, "the fall rescue took over twice on this attempt")), shiftOrAbort(check, "NAVIGATE", failure))),
                anchorAtCrossingPoint(check, site, failure),
                new Guard(new Condition("crossing-flight-ended", sensors -> flightEnded(check, leg, sensors)),
                    abandonPassedTarget(check, leg, failure)),
                new Guard(new Condition("fly-to-crossing", sensors -> true), flyAndPredictDrop(check, leg, failure))));
    }

    private static boolean flightEnded(HunterCheckContext check, HunterAirLeg leg, Sensors sensors) {
        boolean beyondTheCutZone = HunterCrossingSiteRule.beyond(leg.approach().passed(sensors), leg.approach().distance(sensors), HunterCrossingSiteRule.bound(check));
        return flightEnded(sensors.gliding(), awaitingTakeoff(leg, sensors), leg.passedWithoutCut(sensors), beyondTheCutZone);
    }

    static boolean flightEnded(boolean gliding, boolean awaitingTakeoff, boolean passedWithoutCut, boolean beyondTheCutZone) {
        return !gliding && !awaitingTakeoff || gliding && passedWithoutCut && beyondTheCutZone;
    }

    private static boolean awaitingTakeoff(HunterAirLeg leg, Sensors sensors) {
        return !sensors.gliding() && !leg.watch().glided();
    }

    private static Node holdChestPiece(HunterCheckContext check) {
        return EquipmentTree.prepareHeldKeepingHotbar(new InventoryLayout(check.route().world()),
                stack -> GliderSwap.isChestPiece(stack) && !stack.willBreakNextUse(), CHEST_SLOT, check.route().outputs(), check.route().journal());
    }

    private static Node abandonPassedTarget(HunterCheckContext check, HunterAirLeg leg, HunterCheckRecord.Result failure) {
        return checkFallback("NAVIGATE", new HunterPassedWithoutCut(check, leg), shiftOrAbort(check, "NAVIGATE", failure));
    }

    private static Node flyAndPredictDrop(HunterCheckContext check, HunterAirLeg leg, HunterCheckRecord.Result failure) {
        return checkFallback("NAVIGATE", new Parallel("fly-and-predict-portal-drop", ParallelPolicy.ALL, RestartPolicy.ONCE,
            HunterTravelTree.airborne(check.route(), leg.approach()), leg.watch(), new HunterAimPortalDrop(check), new HunterNoteTargetRecheck(check, leg.approach()), new HunterMeasureCrossingFlight(check)),
            shiftOrAbort(check, "NAVIGATE", failure));
    }
}
