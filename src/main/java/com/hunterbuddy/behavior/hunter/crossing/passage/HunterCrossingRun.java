package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.core.result.ExitReason;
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
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropPhysics;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterRescuedCut;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterChooseCrossingTarget;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import net.minecraft.util.math.BlockPos;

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
    private final HunterAscentShaft ascentShaft = new HunterAscentShaft();

    private String crossHeadingNode;
    private String crossingFailure;
    private ExitReason interruption;
    private boolean expiredForUserOrder;
    private double crossHeading;
    private boolean surfaceExitPending;
    private HunterCheckContext skip;
    private java.util.function.Function<Sensors, java.util.OptionalDouble> lavaGap;
    private java.util.function.Predicate<HunterCheckContext> portalContact;


    public boolean botCrossing() { return skip != null || passage.armed(); }

    public boolean skipSelected() { return skip != null; }

    public boolean portalCandidateDue() { return !hold.stayAfterUserCrossing() && !hold.held() && !lineRun.held() && branch.noCurrentBranch()
        && !skipMemory.crossingPostponed() && skipMemory.candidateBeatsReturn(passageZones.openCrossing()); }

    public boolean lateEndDue() { return !hold.stayAfterUserCrossing() && !hold.held() && !lineRun.held() && !hold.crossingRefused()
        && branch.noCurrentBranch() && !skipMemory.crossingPostponed() && skipMemory.best() == null
        && branch.frontierExhausted() && skipMemory.lateEndBeatsReturn(passageZones.openCrossing()); }

    public void deferCrossing(TickContext ctx, HunterCheckContext check) {
        if (check.aim().budgetAbort() && regear.wanted()) hold.waitForRegear(runtime::log);
        if (check.aim().unloadedPoint() != null) hold.waitForChunk(check.aim().unloadedPoint(), runtime::log);
    }


    public boolean userCrossingStayOver() { return hold.stayAfterUserCrossing() && !lineRun.held() && branch.frontiersExhausted() && passageZones.openCrossing() != null; }

    public boolean returnCrossingDue() { return !hold.stayAfterUserCrossing() && !hold.held() && !lineRun.held() && !hold.crossingRefused()
        && !skipMemory.crossingPostponed() && passageZones.openCrossing() != null && !skipMemory.candidateBeatsReturn(passageZones.openCrossing())
        && !(branch.frontierExhausted() && skipMemory.best() == null && skipMemory.lateEndHoldsReturn(passageZones.openCrossing()))
        && (passageZones.sideEnded() || branch.noCurrentBranch() && branch.frontierExhausted()); }

    public boolean crossingWaitsForPlayerToLeave() {
        return !hold.stayAfterUserCrossing() && !lineRun.held() && !hold.crossingRefused() && branch.noCurrentBranch()
            && branch.frontierExhausted() && skipMemory.crossingPostponed()
            && (skipMemory.best() != null || skipMemory.lateBest() != null || passageZones.openCrossing() != null);
    }

    public boolean otherDimensionBranchesOpen() { return !hold.stayAfterUserCrossing() && !lineRun.held() && !hold.crossingRefused() && branch.noCurrentBranch()
        && branch.frontierExhausted() && ownPortals.nearestUnused() != null; }


    public boolean crossingDueNow() {
        String reason = crossingDelayReason();
        if (reason != null) {
            skipMemory.noteNotNow(reason);
            return false;
        }
        return skipMemory.nowBest() != null;
    }

    public boolean crossingNotSelected() { return skip == null; }

    public boolean portalBusy() { return skip != null || crossingApproach.approachKey() != null; }

    public double crossHeading() { return crossHeading; }

    public String crossHeadingNode() { return crossHeadingNode; }

    public String crossingFailure() { return crossingFailure; }

    public HunterCrossingHold crossingHold() { return hold; }



    public HunterCheckContext skip() { return skip; }

    public boolean plannedFallInProgress(Sensors sensors, long nowMs) {
        int attempt = skip == null ? -1 : skip.aim().attemptNumber();
        return skip != null && skip.drop().withinExpectedDuration(nowMs, attempt) && (skip.drop().plannedFallInProgress(sensors, attempt) || anchorAwaitedAboveLava(sensors));
    }

    public boolean noteRescued() {
        if (!platformOrNavigate()) return false;
        skip.drop().noteRescued(skip.aim().attemptNumber());
        return true;
    }

    public void raiseAfterRescue(Sensors sensors, OptionalDouble ground) {
        if (!platformOrNavigate() || skip.aim().target() == null || ground.isEmpty()) return;
        BlockPos target = skip.aim().target();
        int floorY = (int) Math.floor(sensors.y() - ground.getAsDouble()) - 1;
        int raised = HunterGroundBelow.raisedAltitude(target.getY(), OptionalInt.of(floorY), (int) Math.ceil(HunterRescuedCut.safeHeight()), HunterDropPhysics.predict(sensors).fall());
        if (skip.originDimension() == HunterDimension.NETHER) raised = Math.min(raised, Math.max(target.getY(), HunterChooseCrossingTarget.NETHER_MAX_Y));
        if (raised <= target.getY()) return;
        skip.aim().adjustAltitude(new BlockPos(target.getX(), raised, target.getZ()));
        runtime.log("CUT_ALTITUDE_RAISED check=" + skip.id() + " attempt=" + skip.aim().attemptNumber() + " from=" + target.getY() + " to=" + raised + " safeHeight=" + Math.round(HunterRescuedCut.safeHeight()));
    }

    private boolean platformOrNavigate() {
        if (skip == null) return false;
        String stage = skip.stages().current();
        return "PLATFORM".equals(stage) || "NAVIGATE".equals(stage);
    }

    public OptionalDouble fallenSinceCut(Sensors sensors) {
        return skip == null ? OptionalDouble.empty() : skip.drop().fallenSinceCut(sensors);
    }

    public boolean awaitingItsAnchor() { return skip != null && "PLATFORM".equals(skip.stages().current()) && skip.recoveryAnchor() == null; }

    public boolean enteringThePortal() { return skip != null && "ENTER".equals(skip.stages().current()); }

    public boolean waitingInThePortal() { return enteringThePortal() && (passage.armed() || portalContact.test(skip)); }

    private boolean anchorAwaitedAboveLava(Sensors sensors) {
        return "PLATFORM".equals(skip.stages().current()) && skip.drop().cut() != null && skip.drop().anchor() == null
            && lavaGap.apply(sensors).orElse(Double.MAX_VALUE) > skip.route().settings().integer("lava-anchor-margin");
    }


    public boolean surfaceExitPending() { return surfaceExitPending; }

    public boolean flightHeld(HunterDimension dimension) { return hold.awaitingArrivalObsidian() || flightHeld(dimension, surfaceExitPending, hold.lookArrived()); }

    static boolean flightHeld(HunterDimension dimension, boolean surfaceExitPending, boolean lookArrived) {
        return lookArrived || dimension == HunterDimension.OVERWORLD && surfaceExitPending;
    }

    public boolean lookReturnDue() { return hold.lookArrived() && !hold.held() && !hold.crossingRefused() && !lineRun.held() && skip == null
        && passageZones.openCrossing() != null; }

    public void noteCrossHeading(double value) { crossHeading = value; }

    public void noteCrossHeadingNode(String value) { crossHeadingNode = value; }

    public void noteCrossingFailure(String value) { crossingFailure = value; }

    public void noteInterruption(ExitReason value) { interruption = value; }

    public ExitReason interruption() { return interruption; }

    public void noteExpiredForUserOrder(boolean value) { expiredForUserOrder = value; }

    public boolean expiredForUserOrder() { return expiredForUserOrder; }



    public void selectSkip(HunterCheckContext value) { skip = value; }


    public void noteSurfaceExitPending(boolean value) { surfaceExitPending = value; }

    public boolean knownFieldPending() {
        if (passageZones.sideEnded()) return false;
        if (!branch.noCurrentBranch() || crossingApproach.approachKey() != null) return false;
        choice.clearFieldPending();
        HunterNode node = hold.stayAfterUserCrossing() ? null : skipMemory.best();
        if (skipFieldPending(node)) return true;
        if (node != null) return false;
        if (!hold.stayAfterUserCrossing() && !hold.crossingRefused() && branch.frontierExhausted()) {
            choice.clearFieldPending();
            node = skipMemory.lateBest();
            if (skipFieldPending(node)) return true;
            if (node != null) return false;
        }
        return frontierFieldPending();
    }

    private boolean skipFieldPending(HunterNode node) {
        return choice.fieldPending() || node != null && Double.isNaN(nodeDistance(node));
    }

    private boolean frontierFieldPending() {
        choice.clearFieldPending();
        choice.best(skip != null);
        boolean ownPortalSearchDue = (!hold.stayAfterUserCrossing() && !choice.fieldPending() && !hold.crossingRefused()
            && branch.frontierExhausted());
        if (ownPortalSearchDue) ownPortals.noteOwnPortalFieldPending();
        return choice.fieldPending();
    }

    private double nodeDistance(HunterNode node) {
        return navigation.travelDistance(runtime.regions().grid(node.dimension()), player.feet().getX() / 16.0, player.feet().getZ() / 16.0,
            HunterCell.key(node.chunkX(), node.chunkZ()));
    }

    private String crossingDelayReason() {
        if (hold.stayAfterUserCrossing()) {
            return "user-crossing-arrival";
        }
        if (lineRun.held()) {
            return "line-active";
        }
        if ((HunterMapOrders.goPending(runtime.world().server()) || HunterMapOrders.active(runtime.world().server())) && !skipMemory.orderedUserDueNow()) {
            return "map-order";
        }
        if (!branch.following() && !skipMemory.orderedUserDueNow()) {
            return "not-following";
        }
        if (hold.crossingRefused()) {
            return "crossing-refused";
        }
        if (skip != null) {
            return "skip-selected";
        }
        if (crossingApproach.approachKey() != null) {
            return "approach-active";
        }
        if (passageZones.openCrossing() != null && !skipMemory.orderedUserDueNow()) {
            return "open-crossing";
        }
        if (skipMemory.crossingPostponed()) {
            return "postponed";
        }
        return null;
    }


    public HunterAscentShaft ascentShaft() { return ascentShaft; }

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
        this.lavaGap = sensors -> HunterGroundBelow.lavaGap(this.world, sensors);
        this.portalContact = HunterCheckContext::portalContact;
        this.runtime = runtime;
    }

}
