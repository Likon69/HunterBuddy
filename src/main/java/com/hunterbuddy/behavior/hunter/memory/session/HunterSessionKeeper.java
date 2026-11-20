package com.hunterbuddy.behavior.hunter.memory.session;

import com.hunterbuddy.behavior.hunter.crossing.choice.HunterSkip;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchState;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public final class HunterSessionKeeper {
    private final HunterRoute route;

    public HunterSessionKeeper(HunterRoute route) { this.route = route; }

    public void switchDimension(HunterDimension nextDimension) {
        HunterDimension previous = route.session().dimension();
        route.crossingRun().noteSurfaceExitPending(false);
        if (previous != null) route.session().rememberBranch(previous, route.branch().branchState(route.crossingRun().skipSelected()));
        route.branchControl().clearBranch();
        route.flightRecovery().resetFlightAnchor();
        route.pendingCells().clear();
        route.acquisition().deferAcquisition();
        route.branch().reopenFrontiers();
        route.choice().forgetUnknownFrontiers();
        route.choice().ledger().wakeAll();
        route.session().enter(nextDimension);
        if (previous != null && previous != route.session().dimension()) route.runtime().log("ROUTE_DIMENSION_SWITCH from=" + previous + " to=" + route.session().dimension());
        if (route.session().stateRestored()) route.branchControl().logRestored(route.branchControl().applyBranch());
    }

    public HunterPilotState pilotState() {
        Map<HunterDimension, HunterBranchState> snapshot = route.session().branchesSnapshot();
        if (route.session().dimension() != null && !route.session().dataSuspended()) snapshot.put(route.session().dimension(), route.branch().branchState(route.crossingRun().skipSelected()));
        return new HunterPilotState(1, route.choice().attempts(), route.choice().ledger().deferrals(route.runState().clockTick()), snapshot,
            route.runtime().found().reported(), route.skipMemory().skipsStream().filter(node -> !node.user()).map(node -> HunterSkip.at(node,
            route.runState().clockTick())).toList(), route.passageZones().crossings(), false, route.runState().endCandidate(), route.choice().ledger().ends(),
            route.crossingLearning().learningState(), route.lineRun().lineSnapshot() != null ? route.lineRun().lineSnapshot() : route.search().state(),
            route.ownPortals().userPortals().snapshot(), route.pilot().exitState(), route.selection().plan(), route.lineRun().lineState(route.pilot().selectionCrossing(), route.pilot().crossCell()));
    }

    void restore(HunterPilotState state) {
        route.crossingLearning().knowledge().learning().restore(state.learning().betas());
        route.crossingLearning().knowledge().cost().restore(state.learning().durations());
        route.crossingLearning().pending().restore(state.learning().pendingNode(), state.learning().pendingClasses());
        route.runtime().found().restore(state.reportedSites());
        route.choice().restoreAttempts(state.attempts());
        route.choice().ledger().restore(state.deferrals(), state.ends(), route.runState().clockTick());
        route.session().restoreBranches(state.branches());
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
        route.session().markRestored();
        route.branchControl().logRestored(restored);
        route.selection().restore(state.selection());
        route.lineRun().restoreLine(state.line(), route.pilot()::crossSelectionOrder);
    }

    public void completeReturn(HunterCrossing crossing) {
        if (route.session().dimension() != crossing.from()) route.sessionKeeper().switchDimension(crossing.from());
        route.acquisition().noteArrival(false);
        route.acquisition().markAcquired();
        route.choice().ledger().wakeAll();
        if (route.passageZones().crossingsRemoveIf(known -> known.id().equals(crossing.id()))) route.runtime().log("CROSSING_RETURNED crossing=" + crossing.id());
    }

    public CompletableFuture<Void> markSkip(HunterNode node, HunterNode.Skip status) {
        CompletableFuture<Void> saving = route.skipMemory().mark(node, status);
        if (saving == null) return null;
        return CompletableFuture.allOf(saving, route.runtime().regions().savePilotState(pilotState()));
    }
}
