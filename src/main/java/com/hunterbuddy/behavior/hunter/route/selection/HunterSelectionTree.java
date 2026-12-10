package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.following.HunterTrailFlightTree;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.flow.Parallel;
import com.hunterbuddy.behavior.nodes.flow.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.flow.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.recovery.RestartPolicy;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.timing.Delay;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.hunter.regear.site.HunterRegearAirTree;
import com.hunterbuddy.behavior.hunter.route.orders.HunterObsidianHold;
import com.hunterbuddy.behavior.hunter.route.relocation.HunterRelocationTree;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;

public final class HunterSelectionTree {
    private HunterSelectionTree() {}

    public static Node orders(HunterRoute route) {
        HunterSelectionRequest request = new HunterSelectionRequest();
        Node prepare = new Sequence("prepare-selection-order", new HunterReadSelection(route, request),
            new HunterPlanSelection(route, request), new HunterAcceptSelection(route, request));
        return HunterTreeKit.guard("follow-selection-order-pending", () -> HunterMapOrders.selectionPending(route.runtime().world().server())
            && route.crossingRun().skip() == null && !route.crossingApproach().crossingApproachActive() && !route.regear().needed(),
            HunterTreeKit.fallback("SELECTION_ORDER", HunterTreeKit.steadyFlight(route, prepare), new HunterRejectSelection(route, request)));
    }

    public static Node crossOrders(HunterRoute route) {
        HunterSelectionRequest request = new HunterSelectionRequest();
        BooleanSupplier approached = () -> request.approached(request.order());
        Node prepare = new Sequence("prepare-cross-selection-order", HunterTreeKit.steadyFlight(route, new Sequence("read-and-plan-cross-selection",
            new HunterReadSelection(route, request), new HunterPlanSelection(route, request)), approached),
            HunterTreeKit.heldGlide(route, new HunterAwaitCrossPath(route, request)),
            HunterTreeKit.steadyFlight(route, new HunterAcceptCrossSelection(route, request), approached));
        return HunterTreeKit.guard("cross-selection-order-pending", () -> HunterMapOrders.crossSelectionPending(route.runtime().world().server())
            && route.crossingRun().skip() == null && !route.crossingApproach().crossingApproachActive() && !route.regear().needed() && !holdingForObsidian(route)
            && !route.pilot().selectionApproachActive(),
            HunterTreeKit.fallback("CROSS_SELECTION_ORDER", prepare, new HunterRejectSelection(route, request)));
    }

    public static Node holdCrossOrderForRegear(HunterRoute route) {
        return holdGuard(() -> HunterMapOrders.portalCrossingPending(route.runtime().world().server(), route.session().dimension())
            && route.crossingRun().skip() == null && !route.crossingApproach().crossingApproachActive() && !route.regear().needed() && holdingForObsidian(route),
            waitOnTheGround(HunterRegearAirTree.landOnDryFloor(route), sensors -> HunterWaitFloor.safe(route.world(), sensors), reason -> HunterRelocationTree.build(route, reason)));
    }

    public static Node holdGuard(BooleanSupplier holding, Node wait) {
        return HunterTreeKit.guard("cross-selection-held-for-regear", holding, wait);
    }

    public static Node waitOnTheGround(Node land, Predicate<Sensors> safeFloor, Function<String, Node> relocate) {
        return new Selector("land-then-wait-or-refuse",
            new Sequence("land-then-wait-still", land, new Selector("wait-only-on-a-safe-floor",
                new Sequence("safe-floor-wait", new Condition("safe-floor", safeFloor::test), new Delay(Integer.MAX_VALUE)),
                relocate.apply("no-safe-floor"))),
            relocate.apply("no-dry-floor"));
    }

    private static boolean holdingForObsidian(HunterRoute route) {
        return route.requests().obsidianHold().current().kind() == HunterObsidianHold.Kind.HOLD;
    }

    public static Node build(HunterRoute route) {
        HunterSelectionProgress progress = new HunterSelectionProgress(route);
        Node decision = new ReactiveSelector("selection-decisions",
            HunterTreeKit.guard("selection-dimension-changed", () -> route.runtime().world().dimension() != null
                && route.selection().plan().dimension() != route.runtime().world().dimension(),
                new HunterCancelSelection(route, "lost: dimension changed")),
            HunterTreeKit.guard("selection-replaced-by-map-order", () -> HunterMapOrders.otherPending(route.runtime().world().server())
                && !HunterMapOrders.cancelPending(route.runtime().world().server()),
                new Sequence("handoff-selection-to-map-order", new HunterResumeSelectionTrail(route), new HunterCancelSelection(route, "replaced by map order"))),
            HunterTreeKit.guard("selection-cancelled-or-branch-requested", () -> HunterMapOrders.cancelPending(route.runtime().world().server())
                || route.requests().request() != null && route.requests().request().active(), new HunterCancelSelection(route)),
            HunterTreeKit.guard("selection-finished", route.selection()::finished, new HunterFinishSelection(route)),
            new Guard(new Condition("selected-branch-stalled", progress::stalled), relaunchOrSkipStalledBranch(progress, route)),
            HunterTreeKit.guard("selected-branch-pending", route.selection()::pending,
                HunterTreeKit.fallback("SELECTION_BEGIN", new HunterBeginSelectionBranch(route), new HunterAdvanceSelection(route, true))),
            HunterTreeKit.guard("selected-branch-access", route.selection()::accessing,
                HunterTreeKit.fallback("SELECTION_ACCESS", new Sequence("access-selected-branch",
                    selectedBranchAccessBudget(route), new HunterEnterSelectionBranch(route)), new HunterAdvanceSelection(route, true))),
            HunterTreeKit.guard("selected-branch-follow", route.selection()::following,
                HunterTreeKit.fallback("SELECTION_FOLLOW", new Sequence("follow-selected-branch",
                    selectedBranchFollowBudget(route), new HunterAdvanceSelection(route, false)), new HunterAdvanceSelection(route, true))));
        return HunterTreeKit.guard("selection-plan-active", route.selection()::active,
            new Parallel("selection-with-existing-flight", ParallelPolicy.MAIN, RestartPolicy.restart(Integer.MAX_VALUE),
                decision, HunterTrailFlightTree.build(route), new HunterObserveSelectionExits(route)));
    }

    private static Deferred selectedBranchAccessBudget(HunterRoute route) {
        return new Deferred("selected-branch-access-budget", () -> new Timeout(route.selection().budget(), "budget exceeded", new HunterReachSelectionBranch(route)));
    }

    private static Deferred selectedBranchFollowBudget(HunterRoute route) {
        return new Deferred("selected-branch-follow-budget", () -> new Timeout(route.selection().budget(), "budget exceeded", new HunterFollowSelectionBranch(route)));
    }

    private static Selector relaunchOrSkipStalledBranch(HunterSelectionProgress progress, HunterRoute route) {
        return new Selector("relaunch-or-skip-stalled-branch",
                new Sequence("relaunch-stalled-branch", new Condition("not-relaunched-yet", sensors -> !route.selection().relaunched()), new HunterRelaunchSelection(route, progress)),
                new HunterAdvanceSelection(route, "no progress"));
    }
}
