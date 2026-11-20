package com.hunterbuddy.behavior.hunter.memory.session;

import com.hunterbuddy.behavior.hunter.crossing.choice.HunterSkip;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchState;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.search.HunterSearchRequest;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.util.math.BlockPos;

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

    public boolean dataFlightLineValid(double blockX, double blockZ, BlockPos point) {
        HunterGrid grid = route.runtime().regions().grid();
        return grid != null && route.navigation().knownLine(grid, dimension, blockX / 16, blockZ / 16, HunterCell.key(point.getX() >> 4, point.getZ() >> 4));
    }

    public boolean dataSearchLineOnTrail(int chunkX, int chunkZ) {
        HunterGrid grid = route.runtime().regions().grid();
        return grid != null && route.navigation().knownLine(grid, dimension, route.player().x() / 16, route.player().z() / 16, HunterCell.key(chunkX, chunkZ));
    }

    public String groupExclusion() { return dataSuspended ? suspendedSegment : null; }

    public boolean keepsRestoredSegment() { return route.branch().segment().era() == ChunkEra.OLD_112 && route.navigation().trailChunks().follows(route.branch().segment().era()); }

    public void suspendForMissingData(long revision) {
        branches.put(dimension, route.branch().branchState());
        suspendedCell = HunterCell.key(route.navigation().x(), route.navigation().z());
        suspendedSegment = route.branch().branchIdentity(route.runtime().regions().grid());
        suspendedRevision = revision;
        route.branch().clearBranch();
        route.acquisition().deferAcquisition();
        dataSuspended = true;
        route.runtime().log("BRANCH_SUSPENDED reason=data-unavailable revision=" + revision + " kept=branch,exits,received,flown");
        route.search().begin(new HunterSearchRequest(dimension, route.runState().clockTick(), HunterSearchRequest.Reason.DATA_UNAVAILABLE));
    }

    public boolean resumableAfterMissingData() {
        boolean resumeNotRequired = (!dataSuspended || route.acquisition().acquired() || route.crossingRun().arrival()
            && !route.acquisition().acquisitionExpired() || route.branch().lastKnown() != null);
        if (resumeNotRequired) return false;
        HunterGrid grid = route.runtime().regions().grid();
        boolean dataBack = grid != null && grid.perceptionRevision() != suspendedRevision
            && route.navigation().distance(suspendedCell) * 16 <= route.settings().integer("stalled-move-blocks");
        return !route.search().active() || dataBack;
    }

    public void resumeAfterMissingData() {
        dataSuspended = false;
        route.search().end("DATA_RESUMED");
        route.runtime().log("BRANCH_RESUMED reason=data-back-or-inconclusive-search");
        logRestored(route.branch().applyBranch());
    }

    public boolean memoryLoaded() { return route.runtime().regions().memory() != null; }

    public void switchDimension(HunterDimension nextDimension) {
        HunterDimension previous = dimension;
        route.crossingRun().noteSurfaceExitPending(false);
        if (previous != null) branches.put(previous, route.branch().branchState());
        route.branch().clearBranch();
        route.flightRecovery().resetFlightAnchor();
        route.pendingCells().clear();
        route.acquisition().deferAcquisition();
        route.branch().reopenFrontiers();
        route.choice().forgetUnknownFrontiers();
        route.choice().ledger().wakeAll();
        dimension = nextDimension;
        if (previous != null && previous != dimension) route.runtime().log("ROUTE_DIMENSION_SWITCH from=" + previous + " to=" + dimension);
        if (stateRestored) logRestored(route.branch().applyBranch());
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
        route.crossingRun().noteArrival(false);
        route.branch().clearBranch();
        route.acquisition().deferAcquisition();
        route.branch().reopenFrontiers();
        String restored = route.branch().applyBranch();
        stateRestored = true;
        logRestored(restored);
        route.selection().restore(state.selection());
        route.lineRun().restoreLine(state.line());
    }

    private void logRestored(String restored) {
        HunterBranchState branch = branches.get(dimension);
        Long at = branch == null ? null : branch.at();
        route.runtime().log("PILOT_STATE_RESTORED dimension=" + dimension + " case=" + restored + " stage=" + route.runState().stage() + " lastKnown=" + route.branch().lastKnown()
            + " at=" + (at == null ? "null" : Math.round(route.navigation().distance(at))));
    }

    public HunterBranchState savedBranch() { return branches.get(dimension); }

    public void noteDataSuspended(boolean value) { dataSuspended = value; }

    public boolean stateRestored() { return stateRestored; }

    public void rememberBranch(HunterDimension dimension, HunterBranchState state) { branches.put(dimension, state); }
}
