package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.nodes.BaritoneElytraTo;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.ConfirmFlightArrival;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.Fail;
import com.hunterbuddy.behavior.nodes.FlightScope;
import com.hunterbuddy.behavior.nodes.Guard;
import com.hunterbuddy.behavior.nodes.Landing;
import com.hunterbuddy.behavior.nodes.Parallel;
import com.hunterbuddy.behavior.nodes.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.RecordFailure;
import com.hunterbuddy.behavior.nodes.RepeatUntil;
import com.hunterbuddy.behavior.nodes.RestartPolicy;
import com.hunterbuddy.behavior.nodes.Selector;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.SteadyFlight;
import com.hunterbuddy.behavior.nodes.Succeed;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.nodes.Touchdown;
import com.hunterbuddy.behavior.nodes.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.trees.FlightEquipmentTree;
import com.hunterbuddy.behavior.trees.FlightTakeoffTree;
import com.hunterbuddy.behavior.trees.GroundTravel;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

public final class HunterNativeTravelTree {
    private HunterNativeTravelTree() {}

    public static Node build(FlightPlan plan, HunterSettings settings, Supplier<BlockPos> destination,
                             Consumer<String> log, HunterFlightDistance flightDistance) {
        return build(plan, settings, destination, log, flightDistance, false);
    }

    static Node build(FlightPlan plan, HunterSettings settings, Supplier<BlockPos> destination,
                      Consumer<String> log, HunterFlightDistance flightDistance, boolean airApproach) {
        HunterNativeCourse course = new HunterNativeCourse(plan, settings, destination, log, flightDistance);
        int step = settings.integer("portal-stage-seconds") * 20;
        Node nativeFlight = new Timeout(Integer.MAX_VALUE, new WithLease(Set.of(Resource.BARITONE, Resource.ROCKETS), LeasePolicy.WAIT,
            new BaritoneElytraTo(HunterNativeCourse.DESTINATION, plan.baritone, plan.outputs).limit(Integer.MAX_VALUE)));
        Node decision = new ReactiveSelector("native-elytra-travel",
            new Guard(new Condition("native-failed", sensors -> course.failed()), new Succeed()),
            new Guard(new Condition("native-settings-invalid", sensors -> course.settingsInvalid()), fallback(course,
                new Fail(FailureCode.REFUSED, "native advance distance must be smaller than native path distance"))),
            held(new Condition("landing-due", course::landingDue), fallback(course, new Sequence("land-native-flight",
                new HunterHandOffToLanding(course), new Landing(new Timeout(step,
                    new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT, new Sequence("select-floor-and-touch-down",
                        new SteadyFlight(plan, new HunterFindNativeLandingFloor(course)), new Timeout(400, new Touchdown(plan)),
                        new Timeout(100, new ConfirmFlightArrival(plan))))))))),
            held(new Condition("arrived-on-foot", course::arrivedOnFoot), fallback(course,
                new Sequence("finish-native-arrival", FlightEquipmentTree.wear(plan, false), new HunterMarkNativeArrived(course)))),
            held(new Condition("landed-away", course::landedAway), fallback(course,
                new Deferred("finish-native-arrival-on-foot", () -> new Timeout(2400, GroundTravel.horizontal(plan.destination, plan.baritone, plan.outputs))))),
            new Guard(new Condition("flight-reserve-reached", sensors -> course.flightReserveReached()), fallback(course,
                new Fail(FailureCode.BUDGET, "native flight reserve reached"))),
            held(new Condition("needs-preparation", sensors -> course.needsPreparation()), fallback(course,
                new Sequence("prepare-native-flight", FlightEquipmentTree.wear(plan, true), FlightEquipmentTree.rockets(plan),
                    FlightTakeoffTree.build(plan), new HunterMarkPrepared(course)))),
            new Guard(new Condition("flight-prepared", sensors -> course.flightPrepared()), fallback(course,
                new Sequence("fly-native-path", new HunterAimNativePath(course),
                    airApproach ? new Parallel("air-native-path-with-retargeting", ParallelPolicy.ALL, RestartPolicy.ONCE,
                        new HunterRetargetNativePath(course, true), nativeFlight)
                        : new Parallel("native-path-with-retargeting", ParallelPolicy.MAIN, RestartPolicy.ONCE,
                            nativeFlight, fallback(course, new HunterRetargetNativePath(course)))))));
        return FlightScope.unmeasured(plan, new Timeout(Integer.MAX_VALUE, new Sequence("native-travel",
            new RepeatUntil("native-finished", course::finished, Integer.MAX_VALUE, decision), new HunterEndNativeTravel(course))));
    }

    private static Guard held(Condition condition, Node child) {
        return new Guard(condition, child).stayWhile(new Condition("until-finished", sensors -> true));
    }

    private static Node fallback(HunterNativeCourse course, Node branch) {
        return new Selector("fallback(" + branch.name() + ")", new RecordFailure(HunterNativeCourse.FAILURE, branch), new HunterNoteNativeFailure(course));
    }
}
