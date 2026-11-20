package com.hunterbuddy.behavior.hunter.route.acquisition;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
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
    private boolean arrival;
    private boolean acquired;
    private boolean nothingToAcquire;
    private String acquireFailure;

    public HunterAcquisition(HunterRoute route) { this.route = route; }

    public boolean startWindowOpen() { return startWindow; }

    public void closeStartWindow() { startWindow = false; }

    public boolean settled() { return acquired || acquireFailure != null || nothingToAcquire || anchorReturn != null; }

    public boolean arrival() { return arrival; }

    public void noteArrival(boolean value) { arrival = value; }

    public boolean paletteChunksDisabled() { return !paletteChunksEnabled; }

    public boolean trailAcquired() { return acquired; }

    public boolean noTrailYet() { return true; }

    public void markAcquired() { acquired = true; startingHeading = null; route.acquisition().noteArrival(false); returnAnchor = null; route.session().noteDataSuspended(false); }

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

    public void noteAcquisitionFailure(String value) { acquireFailure = value; }

    public void restoreAcquisition(boolean value) { acquired = value; }

    public void deferAcquisition() { acquired = false; }

    public void clearAnchorReturn() { anchorReturn = null; }

    void noteNoTrailAvailable() { nothingToAcquire = true; }

    public void clearNoTrailResult() { nothingToAcquire = false; }

    public void initializePaletteChunks(boolean value) { paletteChunksEnabled = value; }

    public void deferAnchorReturn(Long value) { returnAnchor = value; }

    public void clearDeferredAnchorReturn() { returnAnchor = null; }

    public void clearEraAnchors() { eraAnchors.clear(); }

    public void rememberEraAnchor(Long anchor) { eraAnchors.addLast(anchor); }

    public void forgetFirstEraAnchor() { eraAnchors.removeFirst(); }

    public boolean hasEraAnchor(Long anchor) { return eraAnchors.contains(anchor); }

    public int eraAnchorCount() { return eraAnchors.size(); }
}
