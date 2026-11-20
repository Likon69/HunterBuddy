package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterFindNativeLandingFloor;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterRequirePortalFlightBudget;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalLandingFloor;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterReusedPortalTree;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterRetargetAirApproach;
import com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.mc.inventory.InventoryLayout;
import com.hunterbuddy.behavior.nodes.flight.BaritoneElytraTo;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flight.ConfirmFlightArrival;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.recovery.Fail;
import com.hunterbuddy.behavior.nodes.flight.FlightScope;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.flight.Landing;
import com.hunterbuddy.behavior.nodes.flow.Parallel;
import com.hunterbuddy.behavior.nodes.flow.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.world.PillarUp;
import com.hunterbuddy.behavior.nodes.flow.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.recovery.RecordFailure;
import com.hunterbuddy.behavior.nodes.recovery.RepeatUntil;
import com.hunterbuddy.behavior.nodes.recovery.RestartPolicy;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.flight.SteadyFlight;
import com.hunterbuddy.behavior.nodes.recovery.StopBot;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.flight.Touchdown;
import com.hunterbuddy.behavior.nodes.flow.While;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.trees.inventory.EquipmentTree;
import com.hunterbuddy.behavior.trees.flight.FlightEquipmentTree;
import com.hunterbuddy.behavior.trees.navigation.GroundTravel;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.item.Items;

public final class HunterNativeTravelTree {
    private static final int TOUCHDOWN_TICKS = 400;
    private static final int CONFIRM_TICKS = 100;
    private static final int ON_FOOT_TICKS = 2400;
    private static final int TAKEOFF_PILLAR_TICKS = 400;
    private static final int TAKEOFF_BLOCK_SLOT = 4;

    private HunterNativeTravelTree() {}

    public static Node landing(HunterNativeCourse course) {
        return build(course, HunterNativeTravelTree::flyWithBackgroundRetargeting);
    }

    static Node airborne(HunterNativeCourse course) {
        return build(course, HunterNativeTravelTree::flyWithRetargetingAsPeer);
    }

    static Node portalLanding(HunterNativeCourse course, HunterCheckContext check) {
        FlightPlan plan = course.plan();
        return new Timeout(HunterReusedPortalTree.REACH_TICKS, FlightScope.unmeasured(plan, new Sequence("native-portal-flight",
            new HunterRequirePortalFlightBudget(check), FlightEquipmentTree.wear(plan, true), FlightEquipmentTree.rockets(plan),
            new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT,
                new SteadyFlight(plan, new HunterFindNativeLandingFloor(course, check))),
            new HunterAimNativePath(course), approachPortalFloor(course, plan))));
    }

    private static Node nativePortalAttempt(HunterNativeCourse course) {
        return new WithLease(Set.of(Resource.BARITONE, Resource.ROCKETS), LeasePolicy.WAIT,
            new BaritoneElytraTo(HunterNativeCourse.destinationKey(), course.plan().baritone(), course.plan().outputs(), course::noteAirborne));
    }

    private static Node build(HunterNativeCourse course, Function<HunterNativeCourse, Node> flyPath) {
        return FlightScope.unmeasured(course.plan(), new Timeout(Integer.MAX_VALUE, new Sequence("native-travel",
            travelUntilFinished(course, flyPath), new HunterEndNativeTravel(course))));
    }

    private static Node decide(HunterNativeCourse course, Function<HunterNativeCourse, Node> flyPath) {
        return new ReactiveSelector("native-elytra-travel",
            recoverTakeoff(course),
            recoverStuckTakeoff(course),
            new Guard(new Condition("native-failed", sensors -> course.failed()), new Succeed()),
            refuseInvalidSettings(course),
            landWhenDue(course),
            finishArrivedOnFoot(course),
            walkWhenLandedAway(course),
            stopAtFlightReserve(course),
            prepareFlight(course),
            flyPreparedPath(course, flyPath));
    }

    private static Node recoverTakeoff(HunterNativeCourse course) {
        return held(new Condition("takeoff-recovery-due", sensors -> course.takeoffRecoveryDue()),
            retryTakeoff(course));
    }

    private static Node recoverStuckTakeoff(HunterNativeCourse course) {
        return held(new Condition("takeoff-stuck", sensors -> course.takeoffStuck()),
            exitStuckTakeoff(course));
    }

    private static Node pillarOutOfStuckTakeoff(HunterNativeCourse course) {
        return new Sequence("pillar-out-of-stuck-takeoff",
            new Condition("stuck-pillar-possible", sensors -> course.stuckExit() == HunterTakeoffExit.PILLAR),
            preparePillarBlock(course),
            new Timeout(TAKEOFF_PILLAR_TICKS, new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK, Resource.SLOT, Resource.INTERACT),
                LeasePolicy.WAIT, new PillarUp(ctx -> course.takeoffState().takeoffPillarY(), course.plan().world(), course.plan().outputs()))),
            new HunterEndTakeoffStuck(course, false));
    }

    private static Node stopStuckTakeoff(HunterNativeCourse course) {
        return new Sequence("stop-stuck-takeoff", new HunterEndTakeoffStuck(course, true),
            StopBot.withReason(ExitReason.STOPPED, ctx -> "takeoff stuck: " + course.stuckReason()));
    }

    private static Node pillarForTakeoff(HunterNativeCourse course) {
        return held(new Condition("takeoff-pillar-space", sensors -> course.pillarAvailable()),
            new Sequence("prepare-takeoff-pillar", preparePillarBlock(course),
                guardedPillar(course)));
    }

    private static Node preparePillarBlock(HunterNativeCourse course) {
        return EquipmentTree.prepareHeldKeepingHotbar(new InventoryLayout(course.plan().world()),
            stack -> stack.isOf(Items.OBSIDIAN), TAKEOFF_BLOCK_SLOT, course.plan().outputs(), course.plan().pilot().equipmentJournal());
    }

    private static Node guardedPillar(HunterNativeCourse course) {
        return new While(new Condition("takeoff-pillar-dry", sensors -> course.pillarDry(sensors)),
            climbTakeoffPillar(course));
    }

    private static Node climbTakeoffPillar(HunterNativeCourse course) {
        return new Timeout(TAKEOFF_PILLAR_TICKS, new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK, Resource.SLOT, Resource.INTERACT),
            LeasePolicy.WAIT, new PillarUp(ctx -> course.takeoffState().takeoffPillarY(), course.plan().world(), course.plan().outputs(),
                stack -> stack.isOf(Items.OBSIDIAN))));
    }

    private static Node refuseInvalidSettings(HunterNativeCourse course) {
        return new Guard(new Condition("native-settings-invalid", sensors -> course.settingsInvalid()), fallback(course,
            new Fail(FailureCode.REFUSED, "native advance distance must be smaller than native path distance")));
    }

    private static Node landWhenDue(HunterNativeCourse course) {
        FlightPlan plan = course.plan();
        int step = HunterTreeKit.ticks(course.settings().integer("portal-stage-seconds"));
        return held(new Condition("landing-due", course::landingDue), fallback(course, handOffAndLand(course, plan, step)));
    }

    private static Node finishArrivedOnFoot(HunterNativeCourse course) {
        return held(new Condition("arrived-on-foot", course::arrivedOnFoot), fallback(course,
            markArrivalOnFoot(course)));
    }

    private static Node walkWhenLandedAway(HunterNativeCourse course) {
        FlightPlan plan = course.plan();
        return held(new Condition("landed-away", course::landedAway), fallback(course,
            walkToArrival(plan)));
    }

    private static Node stopAtFlightReserve(HunterNativeCourse course) {
        return new Guard(new Condition("flight-reserve-reached", sensors -> course.flightReserveReached()), fallback(course,
            new Fail(FailureCode.BUDGET, "native flight reserve reached")));
    }

    private static Node prepareFlight(HunterNativeCourse course) {
        FlightPlan plan = course.plan();
        return held(new Condition("needs-preparation", sensors -> course.needsPreparation()), fallback(course,
            prepareNativeFlight(course, plan)));
    }

    private static Node flyPreparedPath(HunterNativeCourse course, Function<HunterNativeCourse, Node> flyPath) {
        return new Guard(new Condition("flight-prepared", sensors -> course.flightPrepared()), fallback(course,
            aimAndFlyNativePath(course, flyPath)));
    }

    private static Node nativeFlight(HunterNativeCourse course) {
        return new Timeout(Integer.MAX_VALUE, new WithLease(Set.of(Resource.BARITONE, Resource.ROCKETS), LeasePolicy.WAIT,
            course.flight()));
    }

    private static Node flyWithBackgroundRetargeting(HunterNativeCourse course) {
        return new Parallel("native-path-with-retargeting", ParallelPolicy.ALL, RestartPolicy.ONCE,
            fallback(course, new HunterRetargetNativePath(course)), nativeFlight(course));
    }

    private static Node flyWithRetargetingAsPeer(HunterNativeCourse course) {
        return new Parallel("air-native-path-with-retargeting", ParallelPolicy.ALL, RestartPolicy.ONCE,
            new HunterRetargetAirApproach(course), nativeFlight(course));
    }

    private static Guard held(Condition condition, Node child) {
        return new Guard(condition, child).stayWhile(new Condition("until-finished", sensors -> true));
    }

    private static Node fallback(HunterNativeCourse course, Node branch) {
        return new Selector("fallback(" + branch.name() + ")", new RecordFailure(HunterNativeCourse.failureKey(), branch), new HunterNoteNativeFailure(course));
    }

    private static Node approachPortalFloor(HunterNativeCourse course, FlightPlan plan) {
        return new ReactiveSelector("approach-selected-portal-floor",
                held(new Condition("portal-landing-due", course::landingDue), handOffAndLandAtPortal(course, plan)),
                new Guard(new Condition("approaching-portal-floor", sensors -> !course.flightState().launched() && !course.landingDue(sensors)),
                    new Sequence("fly-until-portal-handoff", nativePortalAttempt(course),
                        new Fail(FailureCode.UNREACHABLE, "native portal flight ended before the selected landing handoff"))));
    }

    private static Node handOffAndLandAtPortal(HunterNativeCourse course, FlightPlan plan) {
        return new Sequence("land-at-selected-portal-floor",
                    new HunterHandOffToLanding(course), new Landing(new Timeout(HunterTreeKit.ticks(course.settings().integer("portal-stage-seconds")),
                        new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT, confirmPortalTouchdown(plan)))));
    }

    private static Node confirmPortalTouchdown(FlightPlan plan) {
        return new Sequence("touch-down-at-portal",
                            new Timeout(TOUCHDOWN_TICKS, new Touchdown(plan, point -> HunterPortalLandingFloor.allowed(plan.world(), point))),
                            new Timeout(CONFIRM_TICKS, new ConfirmFlightArrival(plan, point -> HunterPortalLandingFloor.allowed(plan.world(), point))));
    }

    private static Node retryTakeoff(HunterNativeCourse course) {
        return new Sequence("recover-failed-takeoff", new HunterBeginTakeoffRetry(course),
                new Selector("pillar-when-clear", pillarForTakeoff(course), new Succeed()), new HunterResumeTakeoff(course));
    }

    private static Node exitStuckTakeoff(HunterNativeCourse course) {
        return new Sequence("exit-stuck-takeoff", new HunterNoteTakeoffStuck(course),
                new Selector("pillar-or-stop", pillarOutOfStuckTakeoff(course), stopStuckTakeoff(course)));
    }

    private static Node handOffAndLand(HunterNativeCourse course, FlightPlan plan, int step) {
        return new Sequence("land-native-flight",
            new HunterHandOffToLanding(course), new Landing(new Timeout(step,
                new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT, selectFloorAndTouchDown(course, plan)))));
    }

    private static Node selectFloorAndTouchDown(HunterNativeCourse course, FlightPlan plan) {
        return new Sequence("select-floor-and-touch-down",
                    new SteadyFlight(plan, new HunterFindNativeLandingFloor(course)), new Timeout(TOUCHDOWN_TICKS, new Touchdown(plan)),
                    new Timeout(CONFIRM_TICKS, new ConfirmFlightArrival(plan)));
    }

    private static Node markArrivalOnFoot(HunterNativeCourse course) {
        return new Sequence("finish-native-arrival", FlightEquipmentTree.wear(course.plan(), false), new HunterMarkNativeArrived(course));
    }

    private static Node walkToArrival(FlightPlan plan) {
        return new Deferred("finish-native-arrival-on-foot", () -> new Timeout(ON_FOOT_TICKS,
                GroundTravel.horizontal(plan.course().destination(), plan.baritone(), plan.outputs())));
    }

    private static Node prepareNativeFlight(HunterNativeCourse course, FlightPlan plan) {
        return new Sequence("prepare-native-flight", FlightEquipmentTree.wear(plan, true), FlightEquipmentTree.rockets(plan),
                new HunterMarkPrepared(course));
    }

    private static Node aimAndFlyNativePath(HunterNativeCourse course, Function<HunterNativeCourse, Node> flyPath) {
        return new Sequence("fly-native-path", new HunterAimNativePath(course), flyPath.apply(course));
    }

    private static Node travelUntilFinished(HunterNativeCourse course, Function<HunterNativeCourse, Node> flyPath) {
        return new RepeatUntil("native-finished", course::finished, Integer.MAX_VALUE, decide(course, flyPath));
    }
}
