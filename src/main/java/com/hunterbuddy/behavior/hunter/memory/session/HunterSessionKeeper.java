package com.hunterbuddy.behavior.hunter.memory.session;

import com.hunterbuddy.behavior.hunter.route.orders.HunterExplorationArea;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterJournal;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionRun;
import com.hunterbuddy.behavior.hunter.route.pilot.HunterPilot;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterUserPortals;
import com.hunterbuddy.behavior.hunter.search.HunterSearchSlots;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineRun;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterCrossingLearning;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassageZones;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterSeenPortalRevival;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterSkipMemory;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterPendingCells;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterFlightRecovery;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchChoice;
import com.hunterbuddy.behavior.hunter.route.acquisition.HunterAcquisition;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingRun;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchControl;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchRun;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterSkip;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingOrigin;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchState;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapSelection;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.route.resume.HunterResumeOutcome;
import net.minecraft.util.math.BlockPos;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchLedger;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public final class HunterSessionKeeper {
    private final HunterRouteSession session;
    private HunterPilotState refusedSnapshot;
    private final HunterBranchRun branch;
    private final HunterBranchControl branchControl;
    private final HunterCrossingRun crossingRun;
    private final HunterAcquisition acquisition;
    private final HunterBranchChoice choice;
    private final HunterFlightRecovery flightRecovery;
    private final HunterPendingCells pendingCells;
    private final HunterRunState runState;
    private final HunterRouteRuntime runtime;
    private final HunterSkipMemory skipMemory;
    private final HunterPassageZones passageZones;
    private final HunterCrossingLearning crossingLearning;
    private final HunterLineRun lineRun;
    private final HunterSearchSlots search;
    private final HunterUserPortals userPortals;
    private final HunterPilot pilot;
    private final HunterSelectionRun selection;



    public void switchDimension(HunterDimension nextDimension) {
        HunterDimension previous = session.dimension();
        crossingRun.noteSurfaceExitPending(false);
        acquisition.clearViewStart();
        if (previous != null) session.rememberBranch(branch.branchState(crossingRun.skipSelected()));
        branchControl.clearBranch();
        flightRecovery.resetFlightAnchor();
        pendingCells.clear();
        acquisition.deferAcquisition();
        branch.reopenFrontiers();
        choice.forgetUnknownFrontiers();
        choice.ledger().wakeAll();
        session.enter(nextDimension);
        List<HunterCrossing> returned = closeStaleCrossings(nextDimension);
        if (previous != null && previous != session.dimension()) {
            runtime.log("ROUTE_DIMENSION_SWITCH from=" + previous + " to=" + session.dimension());
            HunterJournal.get().tally().crossing();
        }
        if (session.stateRestored()) branchControl.logRestored(branchControl.applyBranch());
        acquireNearestAfterFollow(returned);
    }

    public HunterPilotState pilotState() {
        if (refusedSnapshot != null) return refusedSnapshot;
        Map<HunterDimension, HunterBranchState> snapshot = session.branchesSnapshot();
        if (session.dimension() != null && !session.dataSuspended()) snapshot.put(session.dimension(), branch.branchState(crossingRun.skipSelected()));
        return new HunterPilotState(1, choice.attempts(), choice.ledger().deferrals(runState.clockTick()), snapshot,
            runtime.found().reported(), skipMemory.skipsStream().filter(node -> !node.user()).map(node -> HunterSkip.at(node,
            runState.clockTick())).toList(), passageZones.savedCrossings(), false, runState.endCandidate(), choice.ledger().ends(),
            crossingLearning.learningState(), lineRun.lineSnapshot() != null ? lineRun.lineSnapshot() : search.state(),
            userPortals.snapshot(), pilot.exitState(), selection.plan(), lineRun.lineState(pilot.selectionCrossing(), pilot.crossCell()), lineRun.portalExams().state(), lineRun.detour().state(),
            HunterMapSelection.snapshot(runtime.world().server()), HunterMapOrders.snapshot(runtime.world().server()),
            HunterMapOrders.areaCancelQueued(runtime.world().server()) || runState.areaEnded() ? null : session.savedArea(),
            session.savedArea() == null ? null : pilot.inspectedExits());
    }

    public boolean resumeArea(HunterExplorationArea area, HunterDimension dimension, BlockPos feet) {
        String server = runtime.world().server();
        String reason = area.dimension() != dimension ? "other-dimension"
            : !area.contains(feet) ? "outside-area" : null;
        if (reason != null) {
            session.suspendArea(area);
            HunterMapOrders.hideArea(server);
            runtime.log("AREA_RESUME inside=false reason=" + reason);
            HunterResumeOutcome.refuseArea(reason);
            return false;
        }
        session.resumeArea(area);
        HunterMapOrders.showArea(server, area);
        runtime.log("AREA_RESUME dimension=" + area.dimension() + " inside=true");
        return true;
    }

    void restore(HunterPilotState state, BlockPos feet) {
        String server = runtime.world().server();
        if (state.area() == null || HunterMapOrders.areaCancelQueued(server) || HunterMapOrders.areaQueued(server)) {
            session.cancelArea();
            HunterMapOrders.hideArea(server);
        } else if (!resumeArea(state.area(), runtime.world().dimension(), feet)) {
            refusedSnapshot = state;
            return;
        }
        refusedSnapshot = null;
        crossingLearning.knowledge().learning().restore(state.learning().betas());
        crossingLearning.knowledge().cost().restore(state.learning().durations());
        crossingLearning.pending().restore(state.learning().pendingNode(), state.learning().pendingClasses());
        runtime.found().restore(state.reportedSites());
        choice.restoreAttempts(state.attempts());
        choice.ledger().restore(state.deferrals(), state.ends(), runState.clockTick());
        session.restoreBranches(state.branches());
        skipMemory.clearSkips();
        state.skips().stream().map(skip -> skip.node(runState.clockTick())).forEach(skipMemory::retainSkip);
        runtime.log("SEEN_PORTAL_FAILED_CLEARED count=" + HunterSeenPortalRevival.clear(skipMemory.skipsStream().toList(),
            java.util.Arrays.stream(HunterDimension.values()).map(runtime.regions()::grid).filter(java.util.Objects::nonNull)));
        passageZones.clearCrossings();
        passageZones.crossingsAddAll(state.crossings());
        closeStaleCrossings(session.dimension());
        closeReturned();
        runState.noteEndCandidate(state.endCandidate());
        search.restore(state.search());
        if (session.area() != null && search.active()) search.end("EXPLORE_AREA");
        userPortals.restore(state.userPortals());
        pilot.restoreExits(state.exits());
        if (session.area() != null) pilot.restoreInspections(state.inspectedExits());
        acquisition.noteArrival(false);
        acquisition.clearReturned();
        branchControl.clearBranch();
        acquisition.deferAcquisition();
        branch.reopenFrontiers();
        String restored = branchControl.restoreAtStart(state.selection() != null || state.line() != null || HunterMapOrders.goPending(runtime.world().server()));
        session.markRestored();
        branchControl.logRestored(restored);
        lineRun.portalExams().restore(state.exams());
        lineRun.detour().restore(state.kept(), runState.clockTick());
        selection.restore(state.selection());
        lineRun.restoreLine(state.line(), pilot::crossSelectionOrder);
    }

    private List<HunterCrossing> closeStaleCrossings(HunterDimension dimension) {
        List<HunterCrossing> dropped = passageZones.dropStale(dimension);
        dropped.forEach(crossing -> runtime.log("CROSSING_RETURNED crossing=" + crossing.id() + " reason=dimension"));
        if (!dropped.isEmpty()) acquisition.noteReturned();
        return dropped;
    }

    private boolean acquireNearestAfterFollow(List<HunterCrossing> returned) {
        if (crossingRun.crossingHold().lookOnly() && (branch.lastKnown() != null || branch.segment() != null)) return false;
        Double mission = acquisition.missionHeading();
        boolean ordered = returned.stream().anyMatch(crossing -> crossing.synthetic() || crossing.origin() == HunterCrossingOrigin.USER_ORDER);
        if (mission == null && !ordered) return false;
        dropCrossingParks();
        branchControl.acquireNearestAfterEnd(mission != null ? mission : branch.heading(), false);
        return true;
    }

    private void dropCrossingParks() {
        Set<String> parked = choice.ledger().parkedFor(session.dimension(), HunterBranchLedger.CROSSING_NOW);
        if (parked.isEmpty()) return;
        choice.ledger().release(session.dimension(), HunterBranchLedger.CROSSING_NOW);
        runtime.log("BRANCH_PARK_DROPPED ids=" + parked);
    }

    public boolean closeReturned() {
        List<HunterCrossing> closed = passageZones.closeReturned();
        closed.forEach(crossing -> runtime.log("CROSSING_RETURNED crossing=" + crossing.id() + " reason=round-trip"));
        if (!closed.isEmpty()) acquisition.noteReturned();
        return !closed.isEmpty();
    }

    public void completeReturn(HunterCrossing crossing) {
        if (session.dimension() != crossing.from()) switchDimension(crossing.from());
        if (!acquireNearestAfterFollow(List.of(crossing))) {
            acquisition.noteArrival(false);
            acquisition.markAcquired();
        }
        choice.ledger().wakeAll();
        if (passageZones.crossingsRemoveIf(known -> known.id().equals(crossing.id()))) {
            runtime.log("CROSSING_RETURNED crossing=" + crossing.id());
            acquisition.noteReturned();
        }
    }

    public CompletableFuture<Void> markSkip(HunterNode node, HunterNode.Skip status) {
        CompletableFuture<Void> saving = skipMemory.mark(node, status);
        if (saving == null) return null;
        return CompletableFuture.allOf(saving, runtime.regions().savePilotState(pilotState()));
    }

    public HunterSessionKeeper(HunterRouteSession session, HunterBranchRun branch, HunterBranchControl branchControl,
                               HunterCrossingRun crossingRun, HunterAcquisition acquisition, HunterBranchChoice choice,
                               HunterFlightRecovery flightRecovery, HunterPendingCells pendingCells, HunterRunState runState,
                               HunterRouteRuntime runtime, HunterSkipMemory skipMemory, HunterPassageZones passageZones,
                               HunterCrossingLearning crossingLearning, HunterLineRun lineRun, HunterSearchSlots search,
                               HunterUserPortals userPortals, HunterPilot pilot, HunterSelectionRun selection) {
        this.session = session;
        this.branch = branch;
        this.branchControl = branchControl;
        this.crossingRun = crossingRun;
        this.acquisition = acquisition;
        this.choice = choice;
        this.flightRecovery = flightRecovery;
        this.pendingCells = pendingCells;
        this.runState = runState;
        this.runtime = runtime;
        this.skipMemory = skipMemory;
        this.passageZones = passageZones;
        this.crossingLearning = crossingLearning;
        this.lineRun = lineRun;
        this.search = search;
        this.userPortals = userPortals;
        this.pilot = pilot;
        this.selection = selection;
    }

}
