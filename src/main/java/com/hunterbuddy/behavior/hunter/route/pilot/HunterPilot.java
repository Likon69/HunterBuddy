package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import java.util.function.LongPredicate;
import com.hunterbuddy.behavior.hunter.route.orders.HunterOrderState;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterLineTrails;
import com.hunterbuddy.behavior.hunter.route.pilot.HunterPilotPosition;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchControl;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBranchRequests;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingRun;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineRun;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassageZones;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterSkipMemory;
import com.hunterbuddy.behavior.hunter.trail.following.HunterTrailObservation;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterMovement;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterFlightRecovery;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionRun;
import com.hunterbuddy.behavior.hunter.search.HunterSearchSlots;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchChoice;
import com.hunterbuddy.behavior.hunter.route.acquisition.HunterAcquisition;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchRun;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontGoal;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.mc.navigation.BaritoneBridge;
import com.hunterbuddy.behavior.resource.Outputs;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterForkExits;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExitRegistry;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.following.HunterFollowGoal;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterCourse;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineTrack;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.route.orders.HunterPilotCrossingOrders;
import com.hunterbuddy.behavior.hunter.route.orders.HunterPilotOrders;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExit;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.List;
import java.util.Set;
import net.minecraft.util.math.BlockPos;

public final class HunterPilot {

    private final HunterSelectionRun selection;
    private final HunterNavigation navigation;
    private final HunterPilotPosition position;
    private final HunterPilotCourse courseRun;
    private final HunterPilotGoals goalsRun;

    private final HunterPilotProgress progress;
    private final HunterPilotCrossingOrders crossingOrders;
    private final HunterPilotOrders orders;
    private final HunterPilotExits exitsRun;
    private final HunterPilotCandidates candidates;
    private final HunterRouteSession session;
    private final HunterBranchControl branchControl;


    public HunterActivity.Target activityTarget() { return goalsRun.activityTarget(); }
    public boolean activityReturning() { return exitsRun.activityReturning(); }
    public Long producedFront() {
        HunterFrontGoal.Goal goal = goalsRun.producedGoal();
        return goal == null ? null : goal.cell();
    }
    public String returningExit() { return exitsRun.returning(); }
    public List<Long> returnPath() { return exitsRun.returnPath(); }
    public String activityReason() { return goalsRun.activityReason(exitsRun.returning(), exitsRun.returnReason()); }

    public boolean endMode() { return goalsRun.endMode(); }

    public void evaluate(Sensors sensors) {
        if (!progress.beginEvaluation()) return;
        courseRun.beginEvaluation();
        goalsRun.rememberRejection();
        goalsRun.beginEvaluation();
        if (guidedFlight()) courseRun.prepareFlightFacts(sensors);
        else if (courseRun.prepareBranch(goalsRun, exitsRun)) courseRun.evaluateCourse(sensors, candidates, progress, goalsRun);
        progress.diagnose();
    }

    public boolean directOrderTargets(long cell) { return orders.directTargets(cell); }

    public void applyMapOrders(Sensors sensors) {
        position.refreshGrid();
        position.observe(sensors);
        long area = session.areaRevision();
        orders.applyMapOrders();
        if (area != session.areaRevision() && session.outsideArea(session.dimension(), HunterCell.key(navigation.x(), navigation.z()))) branchControl.clearBranch();
    }

    public boolean guidedFlight() { return selection.active() || orders.directActive(); }

    public boolean directOrderActive() { return orders.directActive(); }

    public long directOrderCell() { return orders.directCell(); }

    public boolean directOrderLanding() { return orders.directLanding(); }

    public void beginDirectLanding() { orders.beginDirectLanding(); }

    public int noteDirectFarArrival() { return orders.noteDirectFarArrival(); }

    public void refuseDirectLanding(String reason) { orders.refuseDirectLanding(reason); }

    public boolean directOrderInView() { return orders.directInView(); }

    public String directOrderBranch() { return orders.directBranch(); }

    public boolean cellInView(long cell) { return orders.cellInView(cell); }

    public void approachSelection(long cell) { orders.approachSelection(cell); }

    public boolean selectionApproachActive() { return orders.selectionApproachActive(); }

    public void cancelSelectionApproach() { orders.cancelSelectionApproach(); }

    public String directOrderId() { return orders.directId(); }

    public Double directExitHeading() { return orders.directExitHeading(); }

    public void finishDirectOrder(HunterOrderState state, String reason) { orders.finishDirect(state, reason); }

    public boolean userCrossingAwaiting() { return crossingOrders.userCrossingAwaiting(); }
    public boolean crossPathPending(HunterMapOrders.Order cellOrder, LongPredicate trail) { return crossingOrders.crossPathPending(cellOrder, trail); }
    public String crossSelectionOrder(HunterMapOrders.Order cellOrder, List<HunterLineTrack> tracks, String text) {
        return crossingOrders.crossSelectionOrder(cellOrder, tracks, text); }
    public String crossSelectionOrder(HunterMapOrders.Order cellOrder, List<HunterLineTrack> tracks, String text, LongPredicate trail) {
        return crossingOrders.crossSelectionOrder(cellOrder, tracks, text, trail); }

    public boolean selectionCrossing() { return crossingOrders.selectionCrossing(); }

    public long crossCell() { return crossingOrders.crossCell(); }

    public boolean crossingOrdered(HunterNode node) { return crossingOrders.crossingOrdered(node); }

    public void cancelMapOrder() { orders.cancelMapOrder(); }

    public boolean releaseSelectionCrossing() { return crossingOrders.releaseSelectionOrder(); }

    public void waitOrderForRelocation(String reason) { crossingOrders.waitForRelocation(reason); }

    public void orderRelocated() { crossingOrders.relocationResumed(); }

    public void enterSelectedBranch(String id) { courseRun.enterSelectedBranch(id, goalsRun, exitsRun); }

    public int exitsCreated() { return exitsRun.exitsCreated(); }
    public int exitsForgotten() { return exitsRun.exitsForgotten(); }
    public int exitsOpen() { return exitsRun.exitsOpen(); }

    public void observeSelectionExits() { exitsRun.observeSelectionExits(); }

    public void noteMovement(Sensors sensors) { progress.noteMovement(sensors); }

    public Set<String> inspectedExits() { return exitsRun.registry().inspectedExits(); }

    public void restoreInspections(Set<String> saved) { exitsRun.registry().restoreInspections(saved); }

    public List<HunterExit> exitState() { return exitsRun.exitState(); }




    public NodeResult checkArea(HunterRoute route, TickContext ctx, boolean frontiersReady) {
        return exitsRun.checkArea(route, ctx, frontiersReady);
    }

    public boolean areaExitReachable(HunterRoute route) { return exitsRun.areaExitReachable(route); }

    public HunterFrontier nextAreaExit(HunterRoute route) { return exitsRun.nextAreaExit(route); }

    public void noteAreaExitReached(String id) {
        var registry = exitsRun.registry();
        registry.byId(id).filter(HunterExit::open).filter(exit -> exit.cells().stream().noneMatch(position::touchesUnreceived))
            .ifPresent(registry::noteInspected);
        registry.closeReceived(session.dimension(), Set.of());
    }

    public boolean noOpenExits(HunterDimension dimension) { return exitsRun.noOpenExits(dimension); }

    public void restoreExits(List<HunterExit> saved) { exitsRun.restoreExits(saved); }

    public void restartStall() { progress.restartStall(); }

    public int stalledTicks() { return progress.stalledTicks(); }

    public void noteGoal(BlockPos actual) { progress.noteGoal(actual); }

    public double forwardHeading() { return exitsRun.forwardHeading(); }

    public double missionHeading() { return exitsRun.missionHeading(); }

    public void noteBehindFronts(int count, boolean closed) { progress.noteBehindFronts(count, closed); }

    public void noteAboveKnown(int count) { progress.noteAboveKnown(count); }

    public boolean frontSkipped(long cell) { return goalsRun.frontSkipped(cell); }

    public BlockPos heldDestination() { return goalsRun.destination(); }

    public boolean admittedFront() { return candidates.admittedFront(); }

    public HunterFollowGoal path(Sensors sensors) {
        evaluate(sensors);
        return candidates.path(sensors);
    }

    public BlockPos destination(BlockPos proposed, Sensors sensors) { return goalsRun.destination(proposed, sensors); }

    public void noteFlightFailure() { goalsRun.noteFlightFailure(); }

    public HunterCourse course() { return courseRun.course(); }

    public String courseEndOffset() {
        HunterCourse course = course();
        return course.empty() ? "none" : (HunterCell.x(course.end()) - navigation.x()) + "," + (HunterCell.z(course.end()) - navigation.z());
    }


    public HunterPilot(HunterRouteRuntime runtime, HunterSettings settings, HunterPlayerView player, Outputs outputs,
                       BaritoneBridge baritone, HunterRouteSession session, HunterRunState runState, HunterNavigation navigation,
                       HunterBranchRun branch, HunterAcquisition acquisition, HunterBranchChoice choice, HunterSearchSlots search,
                       HunterSelectionRun selection, HunterFlightRecovery flightRecovery, HunterMovement movement,
                       HunterTrailObservation trailObservation, HunterSkipMemory skipMemory, HunterPassageZones passageZones,
                       HunterLineRun lineRun, HunterCrossingRun crossingRun, HunterBranchRequests requests,
                       HunterBranchControl branchControl, HunterCourse course, HunterPilotPosition position, HunterExitRegistry exits,
                       HunterForkExits forks, HunterLineTrails lineTrails, java.util.function.BooleanSupplier freeFollow) {
        this.selection = selection;
        this.navigation = navigation;
        this.session = session;
        this.branchControl = branchControl;
        this.position = position;
        courseRun = new HunterPilotCourse(position, course, runState, session, branch, navigation, runtime, trailObservation);
        goalsRun = new HunterPilotGoals(position, courseRun, outputs, runState, runtime, selection, flightRecovery, movement, baritone,
            trailObservation, session, requests, player, navigation, crossingRun, branch, acquisition, this::directOrderActive, freeFollow);
        progress = new HunterPilotProgress(position, courseRun, goalsRun, runState, settings, session, runtime, branch, acquisition,
            choice, search, navigation, flightRecovery, player, branchControl, crossingRun, trailObservation);
        exitsRun = new HunterPilotExits(position, goalsRun, exits, forks, runtime, session, navigation, lineRun, player, branch, selection,
            settings, runState, crossingRun, this, acquisition, requests, search, skipMemory, passageZones);
        orders = exitsRun.orders();
        crossingOrders = orders.crossings();
        candidates = new HunterPilotCandidates(position, courseRun, goalsRun, exitsRun, orders, runState, navigation, runtime, selection, player, branch, this, session);
        }

}
