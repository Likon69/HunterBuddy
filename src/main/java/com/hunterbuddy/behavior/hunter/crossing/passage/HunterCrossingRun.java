package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchRun;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchChoice;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterSkipMemory;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineRun;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegear;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterOwnPortals;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterCrossingApproach;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;

public final class HunterCrossingRun {
    private final HunterCrossingApproach crossingApproach;
    private final HunterOwnPortals ownPortals;
    private final HunterRegear regear;
    private final HunterLineRun lineRun;
    private final HunterSkipMemory skipMemory;
    private final HunterPassageZones passageZones;
    private final HunterBranchChoice choice;
    private final HunterBranchRun branch;
    private final HunterCrossingHold hold;
    private final HunterPassage passage;
    private final HunterNavigation navigation;
    private final HunterPlayerView player;
    private final WorldReader world;
    private final HunterRouteRuntime runtime;

    private String crossHeadingNode;
    private String crossingFailure;
    private double crossHeading;
    private boolean surfaceExitPending;
    private HunterCheckContext skip;


    public boolean botCrossing() { return skip != null || this.passage.armed(); }

    public boolean skipSelected() { return skip != null; }

    public boolean portalCandidateDue() { return !hold.stayAfterUserCrossing() && !hold.held() && !this.lineRun.lineActive() && this.branch.noCurrentBranch()
        && !this.skipMemory.crossingPostponed() && this.skipMemory.best() != null; }

    public boolean lateEndDue() { return !hold.stayAfterUserCrossing() && !hold.held() && !this.lineRun.lineActive() && !hold.crossingRefused()
        && this.branch.noCurrentBranch() && !this.skipMemory.crossingPostponed() && this.skipMemory.best() == null
        && this.branch.frontierExhausted() && this.skipMemory.lateBest() != null; }

    public void deferCrossing(TickContext ctx, HunterCheckContext check) {
        if (check.aim().budgetAbort() && this.regear.wanted()) hold.waitForRegear(this.runtime::log);
        if (check.aim().unloadedPoint() != null) hold.waitForChunk(check.aim().unloadedPoint(), this.runtime::log);
    }


    public boolean userCrossingStayOver() { return hold.stayAfterUserCrossing() && this.branch.frontiersExhausted() && this.passageZones.openCrossing() != null; }

    public boolean returnCrossingDue() { return !hold.stayAfterUserCrossing() && !hold.held() && !this.lineRun.lineActive() && !hold.crossingRefused()
        && this.branch.noCurrentBranch() && !this.skipMemory.crossingPostponed() && this.skipMemory.best() == null
        && this.branch.frontierExhausted() && this.passageZones.openCrossing() != null; }

    public boolean crossingWaitsForPlayerToLeave() {
        return !hold.stayAfterUserCrossing() && !this.lineRun.lineActive() && !hold.crossingRefused() && this.branch.noCurrentBranch()
            && this.branch.frontierExhausted() && this.skipMemory.crossingPostponed()
            && (this.skipMemory.best() != null || this.skipMemory.lateBest() != null || this.passageZones.openCrossing() != null);
    }

    public boolean otherDimensionBranchesOpen() { return !hold.stayAfterUserCrossing() && !hold.crossingRefused() && this.branch.noCurrentBranch()
        && this.branch.frontierExhausted() && this.ownPortals.nearestUnused() != null; }


    public boolean crossingDueNow() {
        String reason = crossingDelayReason();
        if (reason != null) {
            this.skipMemory.noteNotNow(reason);
            return false;
        }
        return this.skipMemory.nowBest() != null;
    }

    public boolean crossingNotSelected() { return skip == null; }

    public boolean portalBusy() { return skip != null || this.crossingApproach.approachKey() != null; }

    public double crossHeading() { return crossHeading; }

    public String crossHeadingNode() { return crossHeadingNode; }

    public String crossingFailure() { return crossingFailure; }

    public HunterCrossingHold crossingHold() { return hold; }



    public HunterCheckContext skip() { return skip; }


    boolean surfaceExitPending() { return surfaceExitPending; }

    public void noteCrossHeading(double value) { crossHeading = value; }

    public void noteCrossHeadingNode(String value) { crossHeadingNode = value; }

    public void noteCrossingFailure(String value) { crossingFailure = value; }



    public void selectSkip(HunterCheckContext value) { skip = value; }


    public void noteSurfaceExitPending(boolean value) { surfaceExitPending = value; }

    public boolean knownFieldPending() {
        if (!this.branch.noCurrentBranch() || this.crossingApproach.approachKey() != null) return false;
        this.choice.clearFieldPending();
        HunterNode node = this.hold.stayAfterUserCrossing() ? null : this.skipMemory.best();
        if (skipFieldPending(node)) return true;
        if (node != null) return false;
        if (!this.hold.stayAfterUserCrossing() && !this.hold.crossingRefused() && this.branch.frontierExhausted()) {
            this.choice.clearFieldPending();
            node = this.skipMemory.lateBest();
            if (skipFieldPending(node)) return true;
            if (node != null) return false;
        }
        return frontierFieldPending();
    }

    private boolean skipFieldPending(HunterNode node) {
        return this.choice.fieldPending() || node != null && Double.isNaN(nodeDistance(node));
    }

    private boolean frontierFieldPending() {
        this.choice.clearFieldPending();
        this.choice.best(skip != null);
        boolean ownPortalSearchDue = (!this.hold.stayAfterUserCrossing() && !this.choice.fieldPending() && !this.hold.crossingRefused()
            && this.branch.frontierExhausted());
        if (ownPortalSearchDue) this.ownPortals.noteOwnPortalFieldPending();
        return this.choice.fieldPending();
    }

    private double nodeDistance(HunterNode node) {
        return this.navigation.travelDistance(this.runtime.regions().grid(node.dimension()), this.player.feet().getX() / 16.0, this.player.feet().getZ() / 16.0,
            HunterCell.key(node.chunkX(), node.chunkZ()));
    }

    private String crossingDelayReason() {
        if (hold.stayAfterUserCrossing()) {
            return "user-crossing-arrival";
        }
        if (this.lineRun.lineActive()) {
            return "line-active";
        }
        if (!this.branch.following() && !this.skipMemory.orderedUserDueNow()) {
            return "not-following";
        }
        if (hold.crossingRefused()) {
            return "crossing-refused";
        }
        if (skip != null) {
            return "skip-selected";
        }
        if (this.crossingApproach.approachKey() != null) {
            return "approach-active";
        }
        if (this.passageZones.openCrossing() != null && !this.skipMemory.orderedUserDueNow()) {
            return "open-crossing";
        }
        if (this.skipMemory.crossingPostponed()) {
            return "postponed";
        }
        return null;
    }


    public HunterCrossingRun(HunterCrossingApproach crossingApproach, HunterOwnPortals ownPortals, HunterRegear regear,
                             HunterLineRun lineRun, HunterSkipMemory skipMemory, HunterPassageZones passageZones,
                             HunterBranchChoice choice, HunterBranchRun branch, HunterCrossingHold hold, HunterPassage passage,
                             HunterNavigation navigation, HunterPlayerView player, WorldReader world, HunterRouteRuntime runtime) {
        this.crossingApproach = crossingApproach;
        this.ownPortals = ownPortals;
        this.regear = regear;
        this.lineRun = lineRun;
        this.skipMemory = skipMemory;
        this.passageZones = passageZones;
        this.choice = choice;
        this.branch = branch;
        this.hold = hold;
        this.passage = passage;
        this.navigation = navigation;
        this.player = player;
        this.world = world;
        this.runtime = runtime;
    }

}
