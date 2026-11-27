package com.hunterbuddy.behavior.hunter.flight.following;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterBlockedFlightControl;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterFlightPathGate;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterNoteFlightFailure;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterRetryAfterFlightFailure;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterNativeCourse;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterNativeTravelTree;
import com.hunterbuddy.behavior.hunter.route.branches.HunterEndBranchRequest;
import com.hunterbuddy.behavior.hunter.route.branches.HunterRetainSkipSquares;
import com.hunterbuddy.behavior.hunter.route.composition.HunterNoteRouteFailure;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterWatchLookReturn;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteTree;
import com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.following.HunterObserveRoute;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.timing.Delay;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.flow.Parallel;
import com.hunterbuddy.behavior.nodes.flow.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.flow.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.recovery.RestartPolicy;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.timing.WaitUntil;
import com.hunterbuddy.behavior.trees.flight.FlyToTree;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

public final class HunterTrailFlightTree {
    private static final int LANDING_WAIT_TICKS = 1200;

    private HunterTrailFlightTree() {}

    private record Branch(String label, String flightName, Function<FlightPlan, Node> flight,
                          Function<FlightPlan, List<Node>> services) {}

    public static Node build(HunterRoute route) {
        return new Timeout(Integer.MAX_VALUE, new ReactiveSelector("trail-flight",
            new Guard(new Condition("native-mode", sensors -> route.movement().nativeMode()), nativeBranch(route)),
            new Guard(new Condition("classic-mode", sensors -> route.movement().classicMode()), classicBranch(route))));
    }

    private static Node nativeBranch(HunterRoute route) {
        return branch(route, new Branch("native-mode", "native-trail-flight",
            plan -> nativeFlight(route, plan), plan -> nativeServices(route)));
    }

    private static Node nativeFlight(HunterRoute route, FlightPlan plan) {
        HunterFlightCarrot carrot = new HunterFlightCarrot(route);
        plan.pilot().observeWith(ctx -> carrot.observe(ctx.sensors(), plan));
        HunterNativeCourse course = new HunterTrailCourse(route, plan, carrot::desired);
        course.commandState().trackSendNote(carrot::lavaGapNote);
        return HunterNativeTravelTree.landing(course);
    }

    private static Node classicBranch(HunterRoute route) {
        return branch(route, new Branch("classic-mode", "classic-trail-flight", FlyToTree::build,
            plan -> classicServices(route, plan)));
    }

    private static Node branch(HunterRoute route, Branch branch) {
        return HunterTreeKit.fallback(branch.label(), new Deferred(branch.flightName(), () -> followFlight(route, branch)),
            failureReaction(route, retryAfterFailure(route)));
    }

    private static Node followFlight(HunterRoute route, Branch branch) {
        FlightPlan plan = trailPlan(route);
        HunterBlockedFlightControl control = new HunterBlockedFlightControl(route);
        List<Node> children = new ArrayList<>();
        children.add(new HunterFlightPathGate(route, branch.flight().apply(plan), control));
        children.addAll(branch.services().apply(plan));
        children.addAll(backgroundServices(route, control));
        return new Timeout(Integer.MAX_VALUE, new Parallel("follow-flight", ParallelPolicy.MAIN,
            RestartPolicy.restart(Integer.MAX_VALUE), children.toArray(Node[]::new)));
    }

    private static List<Node> nativeServices(HunterRoute route) {
        return List.of(
            HunterTreeKit.service("recover-flight-or-wait", HunterRouteTree.recoverFlightPath(route)),
            settleRequest(route),
            HunterTreeKit.service("cross-now-or-wait", new Guard(new Condition("selection-inactive-for-crossing", sensors -> !route.pilot().guidedFlight()),
                HunterRouteTree.crossingDueNow(route))),
            HunterTreeKit.service("end-trail-or-wait", new Guard(new Condition("end-mode", sensors -> !route.pilot().guidedFlight() && route.pilot().endMode()),
                HunterRouteTree.end(route))));
    }

    private static Node settleRequest(HunterRoute route) {
        return HunterTreeKit.service("settle-branch-request", new Guard(new Condition("request-reached", sensors -> route.requests().requestReached()),
            HunterTreeKit.fallback("REQUEST", new HunterEndBranchRequest(route), new HunterNoteRouteFailure(route, "REQUEST"))));
    }

    private static List<Node> classicServices(HunterRoute route, FlightPlan plan) {
        return List.of(HunterTreeKit.guard("selection-inactive-for-routing", () -> !route.pilot().guidedFlight(), HunterRouteTree.build(route)), settleRequest(route),
            HunterTreeKit.fallback("STEER", new HunterSteerFlight(route, plan), new HunterNoteRouteFailure(route, "STEER")));
    }

    private static List<Node> backgroundServices(HunterRoute route, HunterBlockedFlightControl control) {
        return List.of(
            HunterTreeKit.fallback("OBSERVE_ROUTE", new HunterObserveRoute(route), new HunterNoteRouteFailure(route, "OBSERVE_ROUTE")),
            HunterTreeKit.fallback("LOOK_WATCH", new HunterWatchLookReturn(route), new HunterNoteRouteFailure(route, "LOOK_WATCH")),
            HunterTreeKit.fallback("RETAIN_SKIPS", new HunterRetainSkipSquares(route), new HunterNoteRouteFailure(route, "RETAIN_SKIPS")),
            HunterTreeKit.fallback("FLIGHT_CONTROL", control, new HunterNoteRouteFailure(route, "FLIGHT_CONTROL")));
    }

    private static Node retryAfterFailure(HunterRoute route) {
        return new Sequence("retry-after-flight-failure", new HunterRetryAfterFlightFailure(route),
            new Parallel("observe-during-flight-retry", ParallelPolicy.MAIN, RestartPolicy.restart(Integer.MAX_VALUE),
                new WaitUntil(new Condition("grounded", sensors -> sensors.onGround() && !sensors.gliding()), LANDING_WAIT_TICKS,
                    new Delay(route.settings().integer("flight-retry-ticks"))), new HunterObserveRoute(route)));
    }

    private static FlightPlan trailPlan(HunterRoute route) {
        FlightPlan plan = HunterTreeKit.flightPlan(route, route.player()::feet);
        plan.pilot().useEquipmentJournal(route.journal());
        if (route.session().dimension() == HunterDimension.OVERWORLD) plan.pilot().cruiseAtLeast(route.settings().integer("overworld-cruise-y"));
        route.movement().installFlightPlan(plan);
        plan.course().continueCruising();
        plan.pilot().allowCruiseRounds(Integer.MAX_VALUE);
        return plan;
    }

    public static Node failureReaction(HunterRoute route, Node lastResort) {
        return new Sequence("flight-failed", new HunterNoteFlightFailure(route), lastResort);
    }
}
