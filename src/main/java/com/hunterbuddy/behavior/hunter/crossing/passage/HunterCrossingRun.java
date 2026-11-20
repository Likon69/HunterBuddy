package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterCrossingRun {
    private final HunterRoute route;
    private boolean arrival;
    private String crossHeadingNode;
    private String crossingFailure;
    private double crossHeading;
    private boolean surfaceExitPending;
    private boolean stayAfterUserCrossing;
    private HunterCheckContext skip;
    private boolean crossingRefused;
    private String crossingRefusal;
    private final HunterCrossingHold crossingHold = new HunterCrossingHold();

    public HunterCrossingRun(HunterRoute route) { this.route = route; }

    public boolean botCrossing() { return skip != null || route.passage().armed(); }

    public boolean skipSelected() { return skip != null; }

    public boolean portalCandidateDue() { return !stayAfterUserCrossing && !crossingHeld() && !route.lineRun().lineActive() && route.branch().noCurrentBranch()
        && !route.skipMemory().crossingPostponed() && route.skipMemory().best() != null; }

    public boolean lateEndDue() { return !stayAfterUserCrossing && !crossingHeld() && !route.lineRun().lineActive() && !crossingRefused
        && route.branch().noCurrentBranch() && !route.skipMemory().crossingPostponed() && route.skipMemory().best() == null
        && route.branch().frontierExhausted() && route.skipMemory().lateBest() != null; }

    public void deferCrossing(TickContext ctx, HunterCheckContext check) {
        if (check.aim().budgetAbort() && route.regear().wanted()) crossingHold.waitForRegear(route.runtime()::log);
        if (check.aim().unloadedPoint() != null) crossingHold.waitForChunk(check.aim().unloadedPoint(), route.runtime()::log);
    }

    public boolean crossingHeld() { return crossingHold.held(route.world()::loaded, route.runtime()::log); }

    public boolean userCrossingStayOver() { return stayAfterUserCrossing && route.branch().frontiersExhausted() && route.passageZones().openCrossing() != null; }

    public boolean returnCrossingDue() { return !stayAfterUserCrossing && !crossingHeld() && !route.lineRun().lineActive() && !crossingRefused
        && route.branch().noCurrentBranch() && !route.skipMemory().crossingPostponed() && route.skipMemory().best() == null
        && route.branch().frontierExhausted() && route.passageZones().openCrossing() != null; }

    public boolean crossingWaitsForPlayerToLeave() {
        return !stayAfterUserCrossing && !route.lineRun().lineActive() && !crossingRefused && route.branch().noCurrentBranch()
            && route.branch().frontierExhausted() && route.skipMemory().crossingPostponed()
            && (route.skipMemory().best() != null || route.skipMemory().lateBest() != null || route.passageZones().openCrossing() != null);
    }

    public boolean otherDimensionBranchesOpen() { return !stayAfterUserCrossing && !crossingRefused && route.branch().noCurrentBranch()
        && route.branch().frontierExhausted() && route.ownPortals().nearestUnused() != null; }

    public void completeReturn(HunterCrossing crossing) {
        if (route.session().dimension() != crossing.from()) route.session().switchDimension(crossing.from());
        arrival = false;
        route.acquisition().markAcquired();
        route.choice().ledger().wakeAll();
        if (route.passageZones().crossingsRemoveIf(known -> known.id().equals(crossing.id()))) route.runtime().log("CROSSING_RETURNED crossing=" + crossing.id());
    }

    public boolean crossingDueNow() {
        String reason = crossingDelayReason();
        if (reason != null) {
            route.skipMemory().noteNotNow(reason);
            return false;
        }
        return route.skipMemory().nowBest() != null;
    }

    public boolean crossingNotSelected() { return skip == null; }

    public boolean portalBusy() { return skip != null || route.crossingApproach().approachKey() != null; }

    public boolean arrival() { return arrival; }

    public double crossHeading() { return crossHeading; }

    public String crossHeadingNode() { return crossHeadingNode; }

    public String crossingFailure() { return crossingFailure; }

    public HunterCrossingHold crossingHold() { return crossingHold; }

    public String crossingRefusal() { return crossingRefusal; }

    public boolean crossingRefused() { return crossingRefused; }

    public HunterCheckContext skip() { return skip; }

    public boolean stayAfterUserCrossing() { return stayAfterUserCrossing; }

    boolean surfaceExitPending() { return surfaceExitPending; }

    public void noteArrival(boolean value) { arrival = value; }

    public void noteCrossHeading(double value) { crossHeading = value; }

    public void noteCrossHeadingNode(String value) { crossHeadingNode = value; }

    public void noteCrossingFailure(String value) { crossingFailure = value; }

    public void noteCrossingRefusal(String value) { crossingRefusal = value; }

    public void noteCrossingRefused(boolean value) { crossingRefused = value; }

    public void selectSkip(HunterCheckContext value) { skip = value; }

    public void noteStayAfterUserCrossing(boolean value) { stayAfterUserCrossing = value; }

    public void noteSurfaceExitPending(boolean value) { surfaceExitPending = value; }

    private String crossingDelayReason() {
        if (stayAfterUserCrossing) {
            return "user-crossing-arrival";
        }
        if (route.lineRun().lineActive()) {
            return "line-active";
        }
        if (!route.branch().following() && !route.skipMemory().orderedUserDueNow()) {
            return "not-following";
        }
        if (crossingRefused) {
            return "crossing-refused";
        }
        if (skip != null) {
            return "skip-selected";
        }
        if (route.crossingApproach().approachKey() != null) {
            return "approach-active";
        }
        if (route.passageZones().openCrossing() != null && !route.skipMemory().orderedUserDueNow()) {
            return "open-crossing";
        }
        if (route.skipMemory().crossingPostponed()) {
            return "postponed";
        }
        return null;
    }

}
