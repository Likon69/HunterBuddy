package com.hunterbuddy.behavior.hunter.route.acquisition;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchLedger;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.search.HunterGroupCandidates;
import com.hunterbuddy.behavior.hunter.search.HunterGroupLookup;
import com.hunterbuddy.behavior.hunter.search.HunterGroupRules;
import com.hunterbuddy.behavior.hunter.search.HunterSearchTarget;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

public final class HunterAcquisition {
    private final HunterRoute route;
    private boolean paletteChunksEnabled;
    private Double startingHeading;
    private final Deque<Long> eraAnchors = new ArrayDeque<>();
    private Long anchorReturn;
    private Long returnAnchor;
    private boolean startWindow = true;
    private boolean acquired;
    private boolean nothingToAcquire;
    private String acquireFailure;

    public HunterAcquisition(HunterRoute route) { this.route = route; }

    public boolean deferOrders() {
        boolean acquisitionNotWaiting = (route.branch().lastKnown() != null || acquired || acquireFailure != null || nothingToAcquire
            || route.search().active() || route.branch().frontierChosen() || anchorReturn != null || route.lineRun().lineActive());
        if (acquisitionNotWaiting) startWindow = false;
        return startWindow;
    }

    public boolean paletteChunksDisabled() { return !paletteChunksEnabled; }

    public boolean trailAcquired() { return acquired; }

    public void beginArrivalAcquisition(double direction) {
        route.branch().clearBranch();
        acquired = false;
        nothingToAcquire = false;
        acquireFailure = null;
        startingHeading = direction;
        route.crossingRun().noteArrival(true);
        route.branch().reopenFrontiers();
    }

    public void reopenIsland(HunterSearchTarget island) {
        if (route.choice().ledger().reopen(route.session().dimension(),
            island.id())) route.runtime().log("BRANCH_REOPENED id=" + island.id() + " dim=" + route.session().dimension() + " was=" + HunterBranchLedger.UNREACHABLE);
        route.search().forgetIsland(route.session().dimension(), island.id());
        route.choice().forgetUnknownFrontiers();
        route.branch().reopenFrontiers();
    }

    public boolean noTrailYet() { return true; }

    public double acquisitionHeading() { return startingHeading == null ? route.branch().heading() : startingHeading; }

    public boolean knownGroupAvailable() {
        HunterGrid grid = route.runtime().regions().grid();
        return grid != null && HunterGroupLookup.find(route, HunterGroupCandidates.fromGrid(grid), HunterGroupRules.of(route.settings()),
            route.branch().branchIdentity(grid)).stream()
            .anyMatch(group -> route.flightRecovery().flightTargetAllowed(group.point(route.player().feet().getY()))
                && route.session().dataSearchLineOnTrail(group.chunkX(), group.chunkZ()));
    }

    public void markAcquired() { acquired = true; startingHeading = null; route.crossingRun().noteArrival(false); returnAnchor = null; route.session().noteDataSuspended(false); }

    public boolean returnAnchorPending() { return returnAnchor != null; }

    void armAnchorReturn() {
        anchorReturn = returnAnchor;
        returnAnchor = null;
        acquired = true;
        route.runtime().log("ACQUIRE_FAILED_RETURN_TO_ANCHOR anchor=" + HunterCell.x(anchorReturn) + "," + HunterCell.z(anchorReturn) + " distance="
            + Math.round(route.navigation().distance(anchorReturn)));
    }

    public boolean acquisitionExpired() { return acquireFailure != null && acquireFailure.startsWith("TIMEOUT"); }

    public boolean returningToAnchor() { return anchorReturn != null; }

    public void beginHeading(Double value) { startingHeading = value; }

    public boolean acquired() { return acquired; }

    public Long anchorReturn() { return anchorReturn; }

    public List<Long> eraAnchors() { return List.copyOf(eraAnchors); }

    public boolean nothingToAcquire() { return nothingToAcquire; }

    public Double startingHeading() { return startingHeading; }

    void noteAcquisitionFailure(String value) { acquireFailure = value; }

    public void restoreAcquisition(boolean value) { acquired = value; }

    public void deferAcquisition() { acquired = false; }

    public void clearAnchorReturn() { anchorReturn = null; }

    void noteNoTrailAvailable() { nothingToAcquire = true; }

    void clearNoTrailResult() { nothingToAcquire = false; }

    public void initializePaletteChunks(boolean value) { paletteChunksEnabled = value; }

    public void deferAnchorReturn(Long value) { returnAnchor = value; }

    public void clearDeferredAnchorReturn() { returnAnchor = null; }

    public void clearEraAnchors() { eraAnchors.clear(); }

    public void rememberEraAnchor(Long anchor) { eraAnchors.addLast(anchor); }

    public void forgetFirstEraAnchor() { eraAnchors.removeFirst(); }

    public boolean hasEraAnchor(Long anchor) { return eraAnchors.contains(anchor); }

    public int eraAnchorCount() { return eraAnchors.size(); }
}
