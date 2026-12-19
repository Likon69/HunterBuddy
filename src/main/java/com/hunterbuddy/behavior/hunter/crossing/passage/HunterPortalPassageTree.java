package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterStepOnto;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckRecord;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterPortalCheckTree;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterFindPortalExit;
import com.hunterbuddy.behavior.hunter.crossing.returns.HunterArrivalFooting;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalShape;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterManualWalk;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterPortalWalkTrace;
import com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.recovery.Fail;
import com.hunterbuddy.behavior.nodes.flow.Parallel;
import com.hunterbuddy.behavior.nodes.flow.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.flow.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.recovery.RepeatUntil;
import com.hunterbuddy.behavior.nodes.recovery.RestartPolicy;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.timing.WaitUntil;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.trees.navigation.GroundTravel;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;

import static com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit.checkFallback;
import static com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit.guard;


public final class HunterPortalPassageTree {
    private static final int PASSAGE_REPEATS = 16;
    private static final int WALK_TICKS = 200;
    private static final int FALL_BELOW_ENTRY = 2;

    private HunterPortalPassageTree() {}

    private record Passage(HunterCheckContext check, HunterDimension target, String stage, HunterCheckRecord.Result failure) {
        boolean aerialEntry() { return check.platform().standing() && target == check.targetDimension(); }

        Node fallback(Node branch) { return checkFallback(stage, branch, HunterCrossingFailures.fail(check, stage, failure)); }

        Node shiftFallback(Node branch) { return checkFallback(stage, branch, HunterCrossingFailures.shiftOrAbort(check, stage, failure)); }

        boolean fellBelowEntry() {
            if (HunterDimension.from(check.route().player().dimensionKey()) != check.originDimension()) return false;
            BlockPos stand = check.reused().stand() != null ? check.reused().stand() : check.portalState().site() == null ? null
                : check.portalState().site().stand().relative(check.portalState().site().front().getOpposite());
            return aerialEntry() && stand != null && check.route().world().feet().getY() <= stand.getY() - FALL_BELOW_ENTRY;
        }

        int stepTicks() { return HunterTreeKit.stageTicks(check.route()); }
    }

    public static Node build(HunterCheckContext check, HunterDimension target) {
        boolean entering = target == check.targetDimension();
        Passage passage = new Passage(check, target, entering ? "ENTER" : "RETURN",
            entering ? HunterCheckRecord.Result.ABORTED : HunterCheckRecord.Result.FAILED_RETURN);
        return new RepeatUntil("passage-confirmed", () -> check.passageConfirmed(target), PASSAGE_REPEATS,
            new ReactiveSelector("portal-passage",
            guard("passage-arrived", check::passageArrived, passage.fallback(new HunterConfirmArrival(check, target))),
            relightGuard(passage),
            guard("passage-expired", check::passageExpired, passage.fallback(new Fail(FailureCode.TIMEOUT, "armed portal passage expired"))),
            guard("cooldown-outside-portal", check::cooldownOutsidePortal, passage.fallback(waitCooldownOver(passage))),
            guard("cooldown-inside-portal", check::cooldownInsidePortal, passage.fallback(leavePortalForCooldown(passage))),
            fellBelowGuard(passage, entering),
            guard("ready-to-enter", () -> true, entering
                ? new Selector("retry-entry-until-stage-timeout", walkInAndWaitForArrivalGuard(passage), new Succeed())
                : passage.fallback(walkInAndWaitForArrivalGuard(passage)))));
    }

    private static Node fellBelowGuard(Passage passage, boolean entering) {
        Node fail = new Fail(FailureCode.UNREACHABLE, "fell below the aerial portal opening");
        return new Guard(new Condition("fell-below-the-aerial-entry", sensors -> passage.fellBelowEntry()), entering ? passage.shiftFallback(fail) : passage.fallback(fail))
            .stayWhile(new Condition("until-shifted", sensors -> true));
    }

    private static Node relightGuard(Passage passage) {
        HunterCheckContext check = passage.check();
        return new Guard(new Condition("portal-out-while-armed", sensors -> check.sourcePortalOutWhileArmed()), passage.fallback(relightWhileArmed(passage)))
            .stayWhile(new Condition("until-relit", sensors -> true));
    }

    private static Node relightWhileArmed(Passage passage) {
        HunterCheckContext check = passage.check();
        return new Sequence("relight-portal-while-armed", new HunterNotePortalOut(check),
            new Timeout(passage.stepTicks(), HunterPortalCheckTree.ignite(check)), new HunterRearmPassage(check));
    }

    private static Node waitCooldownOver(Passage passage) {
        return new Timeout(passage.stepTicks(), new Sequence("wait-outside-portal-for-cooldown",
            new HunterNotePortalCooldown(passage.check()), cooldownWait(passage)));
    }

    private static Node cooldownWait(Passage passage) {
        return new WaitUntil(new Condition("portal-cooldown-over", sensors -> passage.check().portalCooldownOver()), passage.stepTicks());
    }

    private static Node leavePortalForCooldown(Passage passage) {
        return new Selector("leave-portal-or-place-footing", walkOutOfPortal(passage), placeFootingBesidePortal(passage));
    }

    private static Node walkOutOfPortal(Passage passage) {
        return new Sequence("exit-portal-for-cooldown", new HunterFindPortalExit(passage.check(), passage.target()),
            walk(passage, "portal-exit", () -> passage.check().journey().exit()));
    }

    private static Node placeFootingBesidePortal(Passage passage) {
        HunterArrivalFooting footing = new HunterArrivalFooting(passage.check());
        return guard("replaceable-cell-beside-the-frame", footing::neededToLeaveCooldown, new Timeout(passage.stepTicks(), footing.build()));
    }

    private static Node walkInAndWaitForArrivalGuard(Passage passage) {
        return new Parallel("walk-in-and-wait-until-arrival-guard", ParallelPolicy.ALL, RestartPolicy.ONCE,
            new Sequence("walk-and-wait-for-dimension", enterWalk(passage), new HunterWaitDimensionChange(passage.check())),
            new HunterArmPassage(passage.check(), passage.target()));
    }

    private static Node enterWalk(Passage passage) {
        HunterCheckContext check = passage.check();
        return new Deferred("choose-portal-entry-walk", () -> new Timeout(passage.stepTicks(),
            new Selector("inside-or-enter-opening",
                new Condition("already-inside-opening", sensors -> check.portal(passage.target()).contains(check.route().world().feet())
                    && HunterPortalShape.portal(check.route().world(), check.route().world().feet())),
                new ReactiveSelector("inside-portal-or-walk",
                    guard("inside-portal-block", () -> check.feetInsideOwnPortal(passage.target()), new Succeed()),
                    guard("outside-portal-block", () -> true, walkToOpening(passage))))
                .propagateFailures()));
    }

    private static Node walkToOpening(Passage passage) {
        HunterCheckContext check = passage.check();
        return passage.aerialEntry() ? manualAerialEntry(passage)
            : HunterPortalWalkTrace.build(check, "walk-to-opening", () -> check.portal(passage.target()).base(),
                GroundTravel.withoutBreaking(check.portal(passage.target()).base(), check.route().baritone(), check.route().outputs()));
    }

    private static Node manualAerialEntry(Passage passage) {
        HunterCheckContext check = passage.check();
        Supplier<BlockPos> opening = () -> check.reused().stand() != null ? check.reused().stand().relative(check.reused().normal().getOpposite())
            : check.portalState().site().origin().above();
        return new Sequence("manual-aerial-entry",
            walk(passage, "approach-opening", () -> check.reused().stand() != null ? check.reused().stand()
                : check.portalState().site().stand().relative(check.portalState().site().front().getOpposite()), true, HunterManualWalk.RUN_DISTANCE),
            groundIntoOpening(passage, opening));
    }

    private static Node groundIntoOpening(Passage passage, Supplier<BlockPos> opening) {
        HunterCheckContext check = passage.check();
        return new Deferred("step-inside-opening", () -> new Timeout(passage.stepTicks(), HunterPortalWalkTrace.build(check, "step-inside-opening", opening,
            new Selector("ground-entry-or-note", new Timeout(WALK_TICKS, GroundTravel.withoutBreaking(opening.get(), check.route().baritone(), check.route().outputs())),
                new HunterNoteGroundEntryFailure(check, opening)))));
    }

    private static Node walk(Passage passage, String name, Supplier<BlockPos> point) {
        return walk(passage, name, point, false, HunterStepOnto.FINAL_REACH);
    }

    private static Node walk(Passage passage, String name, Supplier<BlockPos> point, boolean running, double reach) {
        HunterCheckContext check = passage.check();
        return new Deferred(name, () -> new Timeout(passage.stepTicks(), HunterPortalWalkTrace.build(check, name, point,
            new Timeout(WALK_TICKS, passage.aerialEntry()
                ? new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT, new HunterStepOnto(check, point, running, reach))
                : GroundTravel.withoutBreaking(point.get(), check.route().baritone(), check.route().outputs())))));
    }
}
