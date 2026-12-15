package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterFindNativeLandingFloor;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterChooseFrameLanding;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterRequirePortalFlightBudget;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterReusedPortalTree;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterRetargetAirApproach;
import com.hunterbuddy.behavior.hunter.flight.takeoff.HunterCrawlHeadTree;
import com.hunterbuddy.behavior.hunter.flight.takeoff.HunterTakeoffOwner;
import com.hunterbuddy.behavior.hunter.flight.takeoff.HunterPortalPlatformTakeoff;
import com.hunterbuddy.behavior.hunter.flight.takeoff.HunterTakeoffTree;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit;
import com.hunterbuddy.behavior.hunter.route.orders.HunterRequireLandedDry;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.nodes.flight.BaritoneElytraTo;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.flight.ConfirmFlightArrival;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterAscentColumn;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPortalWalkProgress;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterStepOut;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.recovery.Fail;
import com.hunterbuddy.behavior.nodes.flight.FlightScope;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.flight.Landing;
import com.hunterbuddy.behavior.nodes.flow.Parallel;
import com.hunterbuddy.behavior.nodes.flow.ParallelPolicy;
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
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.trees.flight.FlightEquipmentTree;
import com.hunterbuddy.behavior.trees.navigation.GroundTravel;
import com.hunterbuddy.behavior.nodes.timing.WaitUntil;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TargetPoint;
import com.hunterbuddy.behavior.nodes.lifecycle.SetValue;
import com.hunterbuddy.behavior.nodes.navigation.WalkTowards;
import java.util.Set;
import java.util.function.Function;

public final class HunterNativeTravelTree {
    private static final int TOUCHDOWN_TICKS = 400;
    private static final int CENTRE_TICKS = 60;
    private static final double CENTRE_RADIUS = 0.3;
    private static final Key<TargetPoint> LAUNCH_CENTRE = new Key<>("hunter-launch-centre", TargetPoint.class, Scope.OWNER, false);
    private static final int CONFIRM_TICKS = 100;
    private static final int ON_FOOT_TICKS = 2400;

    private HunterNativeTravelTree() {}

    public static Node landing(HunterNativeCourse course) {
        return build(course, HunterNativeTravelTree::flyWithBackgroundRetargeting);
    }

    static Node airborne(HunterNativeCourse course) {
        course.enableRelaunch();
        return build(course, HunterNativeTravelTree::flyWithRetargetingAsPeer);
    }

    static Node portalLanding(HunterNativeCourse course, HunterCheckContext check) {
        return portalLanding(course, check, new HunterFindNativeLandingFloor(course, check), new HunterRequirePortalFlightBudget(check));
    }

    static Node supportLanding(HunterNativeCourse course, HunterCheckContext check) {
        return portalLanding(course, check, new HunterChooseFrameLanding(course.plan(), check), HunterRequirePortalFlightBudget.forFrame(check.aim().crossingTicks()));
    }

    private static Node portalLanding(HunterNativeCourse course, HunterCheckContext check, Node floor, Node budget) {
        FlightPlan plan = course.plan();
        return new Timeout(HunterReusedPortalTree.REACH_TICKS, FlightScope.unmeasured(plan, new Sequence("native-portal-flight",
            budget, FlightEquipmentTree.wear(plan, true, "native-portal-flight"), FlightEquipmentTree.rockets(plan),
            new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT,
                new SteadyFlight(plan, floor)),
            new HunterAimNativePath(course), approachPortalFloor(course, plan, check.route()))));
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
        HunterTakeoffOwner takeoff = new HunterTakeoffOwner(course.plan(), course.log(), course.ownShaft(), course.ownPlatform().or(sensors -> course.portalTakeoff().ownLaunch(sensors)),
            sensors -> course.portalTakeoff().handoffFacts(sensors));
        HunterStepOutGate gate = new HunterStepOutGate(course.plan(), course.log());
        return new ReactiveSelector("native-elytra-travel",
            new Guard(new Condition("underground-surface-exit-pending", sensors -> course.flightHeld()),
                new WaitUntil(new Condition("never", sensors -> false), Integer.MAX_VALUE)),
            HunterCrawlHeadTree.clear(course.plan(), course.log(), takeoff),
            recoverTakeoff(course),
            recoverStuckTakeoff(course),
            relaunchWhenLandedEnRoute(course),
            new Guard(new Condition("native-failed", sensors -> course.failed()), new Succeed()),
            refuseInvalidSettings(course),
            landWhenDue(course),
            finishArrivedOnFoot(course),
            walkWhenLandedAway(course),
            stopAtFlightReserve(course),
            walkShortGoal(course),
            prepareFlight(course),
            stepOutOfPortalFrame(course, gate),
            stepOutOfPortalWater(course, gate),
            takeOffFirst(course, takeoff),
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

    private static Node relaunchWhenLandedEnRoute(HunterNativeCourse course) {
        return held(new Condition("landed-en-route", sensors -> course.relaunchDue()), new HunterRelaunchNativeFlight(course));
    }

    private static Node stopStuckTakeoff(HunterNativeCourse course) {
        return new Sequence("stop-stuck-takeoff", new HunterEndTakeoffStuck(course, true),
            StopBot.withReason(ExitReason.STOPPED, ctx -> "takeoff stuck: " + course.stuckReason()));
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

    private static Node walkShortGoal(HunterNativeCourse course) {
        return held(new Condition("goal-nearer-than-air-arrival", course::goalTooNear), fallback(course,
            new Selector("short-goal-on-foot", new Sequence("goal-in-the-players-chunk", new Condition("same-chunk", course::goalInThePlayersChunk), new HunterMarkNativeArrived(course)),
                walkToArrival(course.plan()))));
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

    static Node stepOutOfPortalFrame(HunterNativeCourse course, HunterStepOutGate gate) {
        return held(new Condition("grounded-in-portal-frame", sensors -> stepOutStillDue(course, gate, sensors)), stepOutWalk(course));
    }

    private static boolean stepOutStillDue(HunterNativeCourse course, HunterStepOutGate gate, Sensors sensors) {
        HunterPortalPlatformTakeoff takeoff = course.portalTakeoff();
        boolean onLaunchCell = takeoff.standingOnLaunchCell();
        return HunterStepOutDue.due(HunterStepOutDue.leavingTheFrame(gate.due(sensors), gate.swimming(sensors), onLaunchCell),
            HunterStepOutDue.centringOffTheFrame(HunterStepOutDue.grounded(sensors.onGround(), sensors.gliding(), sensors.inWater(), sensors.submerged()),
                onLaunchCell, onLaunchCell && takeoff.offCentre(), takeoff.centreAttempted()));
    }

    private static Node stepOutOfPortalWater(HunterNativeCourse course, HunterStepOutGate gate) {
        return held(new Condition("swimming-in-portal-frame", sensors -> gate.due(sensors) && gate.swimming(sensors)), fallback(course, stepOutWalk(course)));
    }

    private static Node stepOutWalk(HunterNativeCourse course) {
        return new Sequence("step-out-then-centre-on-the-launch-cell",
            new Selector("step-out-unless-on-the-launch-cell", new Condition("already-on-the-launch-cell", sensors -> course.portalTakeoff().standingOnLaunchCell()),
                new Sequence("step-out-and-forget-the-centring", new InventoryMilestone("forget-the-centring-attempt", ctx -> course.portalTakeoff().forgetCentreAttempt()),
                    stepOutOfTheFrame(course))),
            centreOnTheLaunchCell(course));
    }

    private static Node centreOnTheLaunchCell(HunterNativeCourse course) {
        FlightPlan plan = course.plan();
        Node walk = new Timeout(CENTRE_TICKS, new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT,
            HunterPortalWalkProgress.toward(() -> course.portalTakeoff().launchCell().orElseGet(plan.world()::feet),
                new WalkTowards(LAUNCH_CENTRE, CENTRE_RADIUS, plan.world(), plan.outputs()))));
        return new Selector("centre-on-the-launch-cell-or-go-on",
            new Sequence("centre-on-the-launch-cell", new Condition("launch-cell-known", sensors -> course.portalTakeoff().launchCell().isPresent()),
                new InventoryMilestone("note-the-centring-attempt", ctx -> course.portalTakeoff().noteCentreAttempted()),
                new SetValue<>(LAUNCH_CENTRE, ctx -> HunterPortalPlatformTakeoff.centreOf(course.portalTakeoff().launchCell().orElseThrow())), walk),
            new Succeed());
    }

    private static Node stepOutOfTheFrame(HunterNativeCourse course) {
        FlightPlan plan = course.plan();
        return HunterStepOut.walk("step-out-before-takeoff", new HunterStepOut.Travel(plan.world(), plan.outputs(), plan.baritone(), course.log()),
                course.portalTakeoff()::launchCell, (from, to) -> "TAKEOFF_STEP_OUT from=" + from.toShortString() + " to=" + to.toShortString()
                    + " medium=" + HunterAscentColumn.medium(plan.world(), to)
                    + " protectedAbove=" + HunterAscentColumn.protectedAbove(plan.world(), plan.outputs()) + " elytraDestinationSet=" + (plan.baritone().elytraDestination() != null));
    }

    private static Node takeOffFirst(HunterNativeCourse course, HunterTakeoffOwner owner) {
        return held(new Condition("own-takeoff-due", owner::due), HunterTakeoffTree.attempt(course.plan(), owner));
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
        Node retarget = new RepeatUntil("retarget-after-failure", () -> false, Integer.MAX_VALUE, fallback(course, new HunterRetargetNativePath(course)));
        return new Parallel("native-path-with-retargeting", ParallelPolicy.ALL, RestartPolicy.ONCE, retarget, nativeFlight(course));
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

    private static Node approachPortalFloor(HunterNativeCourse course, FlightPlan plan, HunterRoute route) {
        return new ReactiveSelector("approach-selected-portal-floor",
                held(new Condition("portal-landing-due", course::landingDue), handOffAndLandAtPortal(course, plan, route)),
                new Guard(new Condition("approaching-portal-floor", sensors -> !course.flightState().launched() && !course.landingDue(sensors)),
                    new Sequence("fly-until-portal-handoff", nativePortalAttempt(course),
                        new Fail(FailureCode.UNREACHABLE, "native portal flight ended before the selected landing handoff"))));
    }

    private static Node handOffAndLandAtPortal(HunterNativeCourse course, FlightPlan plan, HunterRoute route) {
        return new Timeout(HunterTreeKit.ticks(course.settings().integer("portal-stage-seconds")),
            new Sequence("land-with-baritone", new HunterAimLandingFloor(course),
                new Selector("baritone-lands-or-already-landed",
                    new WithLease(Set.of(Resource.BARITONE, Resource.ROCKETS), LeasePolicy.WAIT,
                        new BaritoneElytraTo(HunterNativeCourse.destinationKey(), plan.baritone(), plan.outputs())),
                    new Condition("landed-on-the-ground", sensors -> sensors.onGround() && !sensors.gliding())),
                new Timeout(CONFIRM_TICKS, new HunterRequireLandedDry(route))));
    }

    private static Node retryTakeoff(HunterNativeCourse course) {
        return new Sequence("recover-failed-takeoff", new HunterBeginTakeoffRetry(course), new HunterResumeTakeoff(course));
    }

    private static Node exitStuckTakeoff(HunterNativeCourse course) {
        return new Sequence("exit-stuck-takeoff", new HunterNoteTakeoffStuck(course), stopStuckTakeoff(course));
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
        return new Sequence("finish-native-arrival", FlightEquipmentTree.wear(course.plan(), false, "finish-native-arrival"), new HunterMarkNativeArrived(course));
    }

    private static Node walkToArrival(FlightPlan plan) {
        return new Deferred("finish-native-arrival-on-foot", () -> new Timeout(ON_FOOT_TICKS,
                GroundTravel.horizontal(plan.course().destination(), plan.baritone(), plan.outputs())));
    }

    private static Node prepareNativeFlight(HunterNativeCourse course, FlightPlan plan) {
        return new Sequence("prepare-native-flight", FlightEquipmentTree.wear(plan, true, "prepare-native-flight"), FlightEquipmentTree.rockets(plan),
                new HunterMarkPrepared(course));
    }

    private static Node aimAndFlyNativePath(HunterNativeCourse course, Function<HunterNativeCourse, Node> flyPath) {
        return new Sequence("fly-native-path", new HunterAimNativePath(course), flyPath.apply(course));
    }

    private static Node travelUntilFinished(HunterNativeCourse course, Function<HunterNativeCourse, Node> flyPath) {
        return new RepeatUntil("native-finished", course::finished, Integer.MAX_VALUE, decide(course, flyPath));
    }
}
