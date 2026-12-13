package com.hunterbuddy.behavior.hunter.route.acquisition;

import com.hunterbuddy.behavior.hunter.spatial.HunterDegrees;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class HunterAcquisition {
    private final HunterRouteSession session;
    private final HunterNavigation navigation;
    private final HunterRouteRuntime runtime;

    private final boolean paletteChunksEnabled;
    private Double startingHeading;
    private final Map<HunterDimension, Double> missionHeadings = new HashMap<>();
    private final Deque<Long> eraAnchors = new ArrayDeque<>();
    private Long anchorReturn;
    private Long returnAnchor;
    private boolean startWindow = true;
    private boolean arrival;
    private boolean viewEntry;
    private boolean returned;
    private boolean selectionEnd;
    private boolean pastTheEnd;
    private HunterDimension noTraceReturnIn;
    private String arrivalNode;
    private boolean acquired;
    private boolean waitingForFrontiers;
    private boolean nothingToAcquire;
    private Double viewHeading;
    private String acquireFailure;


    public boolean startWindowOpen() { return startWindow; }

    public void closeStartWindow() { startWindow = false; }

    public boolean settled() { return acquired || acquireFailure != null || nothingToAcquire || anchorReturn != null; }

    public void noteViewStart(double heading) { viewHeading = heading; }

    public boolean viewStart() { return viewHeading != null; }

    public double viewHeading() { return viewHeading; }

    public void clearViewStart() { viewHeading = null; }

    public boolean arrival() { return arrival; }

    public boolean viewEntry() { return viewEntry; }

    public void noteViewEntry() { viewEntry = true; }

    public boolean returned() { return returned; }

    public void noteReturned() { returned = true; }

    public void clearReturned() { returned = false; }

    public boolean selectionEnd() { return selectionEnd; }

    public boolean lookPastTheEnd() { return pastTheEnd; }

    public void noteSelectionEnd(boolean lookPastTheEnd) {
        selectionEnd = true;
        pastTheEnd = lookPastTheEnd;
    }

    public void noteArrival(boolean value) {
        arrival = value;
        viewEntry = false;
        if (value) returned = false;
        selectionEnd = false;
        pastTheEnd = false;
        arrivalNode = null;
        noTraceReturnIn = null;
    }

    public void noteCrossingArrival(String node) {
        noteArrival(true);
        arrivalNode = node;
    }

    public void requestNoTraceReturn() { noTraceReturnIn = session.dimension(); }

    public boolean noTraceReturnPending() { return noTraceReturnIn != null && noTraceReturnIn == session.dimension(); }

    public void clearNoTraceReturn() { noTraceReturnIn = null; }

    public boolean crossingArrival() { return arrival && arrivalNode != null; }

    public String arrivalNode() { return arrivalNode; }

    public boolean paletteChunksDisabled() { return !paletteChunksEnabled; }

    public boolean trailAcquired() { return acquired; }

    public boolean waitingForFrontiers() { return waitingForFrontiers; }

    public void noteFrontierWait(boolean value) { waitingForFrontiers = value; }

    public boolean noTrailYet() { return true; }

    private int emptyVerdicts;
    private long verdictRevision;

    public int noteNothingToAcquire() {
        if (verdictRevision != session.areaRevision()) {
            verdictRevision = session.areaRevision();
            clearEmptyVerdicts();
        }
        return ++emptyVerdicts;
    }

    public void clearEmptyVerdicts() { emptyVerdicts = 0; }

    public void markAcquired() { emptyVerdicts = 0; acquired = true; startingHeading = null; noteArrival(false); returnAnchor = null; session.noteDataSuspended(false); }

    public boolean returnAnchorPending() { return returnAnchor != null; }

    void armAnchorReturn() {
        anchorReturn = returnAnchor;
        returnAnchor = null;
        acquired = true;
        runtime.log("ACQUIRE_FAILED_RETURN_TO_ANCHOR anchor=" + HunterCell.x(anchorReturn) + "," + HunterCell.z(anchorReturn) + " distance="
            + Math.round(navigation.distance(anchorReturn)));
    }

    public boolean verdictReturned() { return acquisitionExpired() || nothingToAcquire; }

    public boolean acquisitionExpired() { return acquireFailure != null && acquireFailure.startsWith("TIMEOUT"); }

    public boolean returningToAnchor() { return anchorReturn != null; }

    public void beginHeading(Double value) {
        startingHeading = value;
        if (value != null) beginMission(value, "acquisition");
    }

    public void beginMission(double value, String source) {
        Double previous = missionHeadings.put(session.dimension(), value);
        if (previous != null && HunterDegrees.of(previous) == HunterDegrees.of(value)) return;
        runtime.log("MISSION_SET source=" + source + " heading=" + HunterDegrees.of(value) + " dim=" + session.dimension());
    }

    public void aimMission(long from, long to, String source) {
        if (from != to) beginMission(Math.atan2(HunterCell.z(to) - HunterCell.z(from), HunterCell.x(to) - HunterCell.x(from)), source);
    }

    public Double missionHeading() { return missionHeadings.get(session.dimension()); }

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


    public void deferAnchorReturn(Long value) { returnAnchor = value; }

    public void clearDeferredAnchorReturn() { returnAnchor = null; }

    public void clearEraAnchors() { eraAnchors.clear(); }

    public void rememberEraAnchor(Long anchor) { eraAnchors.addLast(anchor); }

    public void forgetFirstEraAnchor() { eraAnchors.removeFirst(); }

    public boolean hasEraAnchor(Long anchor) { return eraAnchors.contains(anchor); }

    public int eraAnchorCount() { return eraAnchors.size(); }

    public HunterAcquisition(HunterRouteSession session, HunterNavigation navigation, HunterRouteRuntime runtime, boolean paletteChunksEnabled, Double startHeading) {
        this.session = session;
        this.navigation = navigation;
        this.runtime = runtime;
        this.paletteChunksEnabled = paletteChunksEnabled;
        startingHeading = startHeading;
    }

}
