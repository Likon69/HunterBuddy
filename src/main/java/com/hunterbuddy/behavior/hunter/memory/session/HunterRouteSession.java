package com.hunterbuddy.behavior.hunter.memory.session;

import com.hunterbuddy.behavior.hunter.crossing.choice.HunterSkip;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchState;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.EnumMap;
import java.util.Map;

public final class HunterRouteSession {
    private final HunterRoute route;
    private HunterDimension dimension;
    private final Map<HunterDimension, HunterBranchState> branches = new EnumMap<>(HunterDimension.class);
    private boolean stateRestored;
    private boolean dataSuspended;
    private long suspendedRevision;
    private long suspendedCell;
    private String suspendedSegment;

    public HunterRouteSession(HunterRoute route) { this.route = route; }

    public HunterDimension dimension() { return dimension; }

    public boolean pilotStatePending() { return !stateRestored; }

    public String groupExclusion() { return dataSuspended ? suspendedSegment : null; }

    public boolean memoryLoaded() { return route.runtime().regions().memory() != null; }

    public void switchDimension(HunterDimension nextDimension) {
        HunterDimension previous = dimension;
        route.crossingRun().noteSurfaceExitPending(false);
        if (previous != null) branches.put(previous, route.branch().branchState());
        route.branchControl().clearBranch();
        route.flightRecovery().resetFlightAnchor();
        route.pendingCells().clear();
        route.acquisition().deferAcquisition();
        route.branch().reopenFrontiers();
        route.choice().forgetUnknownFrontiers();
        route.choice().ledger().wakeAll();
        dimension = nextDimension;
        if (previous != null && previous != dimension) route.runtime().log("ROUTE_DIMENSION_SWITCH from=" + previous + " to=" + dimension);
        if (stateRestored) route.branchControl().logRestored(route.branchControl().applyBranch());
    }

    public HunterPilotState pilotState() {
        Map<HunterDimension, HunterBranchState> snapshot = new EnumMap<>(branches);
        if (dimension != null && !dataSuspended) snapshot.put(dimension, route.branch().branchState());
        return new HunterPilotState(1, route.choice().attempts(), route.choice().ledger().deferrals(route.runState().clockTick()), snapshot,
            route.runtime().found().reported(), route.skipMemory().skipsStream().filter(node -> !node.user()).map(node -> HunterSkip.at(node,
            route.runState().clockTick())).toList(), route.passageZones().crossings(), false, route.runState().endCandidate(), route.choice().ledger().ends(),
            route.crossingLearning().learningState(), route.lineRun().lineSnapshot() != null ? route.lineRun().lineSnapshot() : route.search().state(),
            route.ownPortals().userPortals().snapshot(), route.pilot().exitState(), route.selection().plan(), route.lineRun().lineState());
    }

    void restore(HunterPilotState state) {
        route.crossingLearning().knowledge().learning().restore(state.learning().betas());
        route.crossingLearning().knowledge().cost().restore(state.learning().durations());
        route.crossingLearning().pending().restore(state.learning().pendingNode(), state.learning().pendingClasses());
        route.runtime().found().restore(state.reportedSites());
        route.choice().restoreAttempts(state.attempts());
        route.choice().ledger().restore(state.deferrals(), state.ends(), route.runState().clockTick());
        branches.clear();
        branches.putAll(state.branches());
        route.skipMemory().clearSkips();
        state.skips().stream().map(skip -> skip.node(route.runState().clockTick())).forEach(route.skipMemory()::retainSkip);
        route.passageZones().clearCrossings();
        route.passageZones().crossingsAddAll(state.crossings());
        route.runState().noteEndCandidate(state.endCandidate());
        route.search().restore(state.search());
        route.ownPortals().userPortals().restore(state.userPortals());
        route.pilot().restoreExits(state.exits());
        route.acquisition().noteArrival(false);
        route.branchControl().clearBranch();
        route.acquisition().deferAcquisition();
        route.branch().reopenFrontiers();
        String restored = route.branchControl().applyBranch();
        stateRestored = true;
        route.branchControl().logRestored(restored);
        route.selection().restore(state.selection());
        route.lineRun().restoreLine(state.line());
    }

    public HunterBranchState savedBranch() { return branches.get(dimension); }

    public void noteDataSuspended(boolean value) { dataSuspended = value; }

    public boolean stateRestored() { return stateRestored; }

    public void suspend(long revision, long cell, String segment) {
        suspendedCell = cell;
        suspendedSegment = segment;
        suspendedRevision = revision;
    }

    public boolean dataSuspended() { return dataSuspended; }

    public long suspendedRevision() { return suspendedRevision; }

    public long suspendedCell() { return suspendedCell; }

    public void rememberBranch(HunterDimension dimension, HunterBranchState state) { branches.put(dimension, state); }
}
