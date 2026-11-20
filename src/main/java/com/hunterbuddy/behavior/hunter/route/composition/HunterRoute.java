package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.hunter.crossing.approach.HunterCrossingApproach;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterCrossingCost;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterCrossingGain;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterCrossingLearning;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterCrossingState;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterCrossingValue;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterKnowledge;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterSignalLearning;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterSkipMemory;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingRun;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassage;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassageZones;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterOwnPortals;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterUserPortals;
import com.hunterbuddy.behavior.hunter.flight.lava.HunterLavaClearance;
import com.hunterbuddy.behavior.hunter.flight.lava.HunterLavaHazard;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterFlightRecovery;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterFlightDistance;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterMovement;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterMeasurements;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterPendingCells;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegear;
import com.hunterbuddy.behavior.hunter.route.acquisition.HunterAcquisition;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchChoice;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchLedger;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchRun;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineRun;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBranchRequest;
import com.hunterbuddy.behavior.hunter.route.pilot.HunterPilot;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionRun;
import com.hunterbuddy.behavior.hunter.search.HunterSearchSlots;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.following.HunterTrailObservation;
import com.hunterbuddy.behavior.hunter.trail.following.HunterTrailProgressTracker;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterKnownPaths;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailFronts;
import com.hunterbuddy.behavior.mc.navigation.BaritoneBridge;
import com.hunterbuddy.behavior.mc.inventory.BlackboardEquipmentJournal;
import com.hunterbuddy.behavior.mc.inventory.EquipmentJournal;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.resource.Outputs;
import java.util.Objects;
import net.minecraft.util.math.BlockPos;

public final class HunterRoute {

    private final HunterBranchRun branch = new HunterBranchRun(this);
    private final HunterAcquisition acquisition = new HunterAcquisition(this);
    private final HunterLineRun lineRun = new HunterLineRun(this);
    private final HunterTrailProgressTracker trailProgressTracker = new HunterTrailProgressTracker(this);
    private final HunterTrailObservation trailObservation = new HunterTrailObservation(this);
    private final HunterRunState runState = new HunterRunState(this);
    private final HunterRouteSession session = new HunterRouteSession(this);
    private final HunterFlightRecovery flightRecovery = new HunterFlightRecovery(this);
    private final HunterCrossingRun crossingRun = new HunterCrossingRun(this);
    private final HunterCrossingApproach crossingApproach = new HunterCrossingApproach(this);
    private final HunterCrossingLearning crossingLearning = new HunterCrossingLearning();
    private final HunterRouteRuntime runtime;
    private final HunterSettings settings;
    private final WorldReader world;
    private final HunterPlayerView player;
    private final BaritoneBridge baritone;
    private final Outputs outputs;
    private final EquipmentJournal journal = new BlackboardEquipmentJournal("hunter", null);
    private final HunterNavigation navigation;
    private final HunterPilot pilot = new HunterPilot(this);

    private final HunterPassage passage;
    private final HunterFlightDistance flightDistance = new HunterFlightDistance();
    private final HunterRegear regear;
    private final HunterBranchChoice choice = new HunterBranchChoice(this);
    private final HunterMovement movement = new HunterMovement(this);
    private final HunterOwnPortals ownPortals = new HunterOwnPortals(this);
    private final HunterLavaHazard lava = new HunterLavaHazard(this);
    private final HunterSearchSlots search;
    private final HunterPendingCells pendingCells;
    private final HunterPassageZones passageZones = new HunterPassageZones(this);

    private final HunterCrossingState crossingState;

    private final HunterSkipMemory skipMemory;

    private final HunterSelectionRun selection = new HunterSelectionRun(this);

    public HunterRoute(HunterRouteRuntime runtime, HunterSettings settings, WorldReader world, BaritoneBridge baritone, Outputs outputs, HunterPassage passage,
        HunterPlayerView player, HunterNavigation navigation) {
        this.runtime = runtime;
        search = new HunterSearchSlots(runtime::log);
        this.settings = settings;
        this.world = world;
        pendingCells = new HunterPendingCells(world);
        lava().initializeClearance(new HunterLavaClearance(lava()::floorBelow,
            lava()::flyingUnderCeiling, () -> settings.integer("nether-lava-clearance")));
        this.baritone = baritone;
        this.outputs = outputs;
        this.passage = passage;
        this.player = Objects.requireNonNull(player);
        this.navigation = Objects.requireNonNull(navigation);
        navigation.bindRoute(this);
        navigation().initializeFronts(new HunterTrailFronts(navigation.trailChunks()));
        navigation.trailChunks().kind(settings.trailKind());
        skipMemory = new HunterSkipMemory(this);
        crossingState = new HunterCrossingState(settings, runtime::log);
        crossingLearning().initializeKnowledge(new HunterKnowledge(new HunterSignalLearning(settings), new HunterCrossingCost(settings), new HunterCrossingGain(settings)));
        crossingLearning().initializeCrossingValue(new HunterCrossingValue(settings));
        navigation().initializePaths(new HunterKnownPaths(navigation, () -> navigation().tuning().highwayTolerance(), player::viewDistance,
            () -> settings.integer("analysis-ticks"), runState()::clockTick, runtime::log));
        acquisition().beginHeading(!player.present() ? null : Math.toRadians(player.yaw() + 90));
        branch().followHeading(acquisition().startingHeading() == null ? 0 : acquisition().startingHeading());
        acquisition().initializePaletteChunks(player.paletteChunksEnabled());
        regear = new HunterRegear(this);
        ownPortals().initializeUserPortals(new HunterUserPortals(settings, runtime::log, () -> runtime.world().arrival(), startOf(player)));
        runtime.world().ignoreArrivalsWhile(crossingRun()::botCrossing);
        session().switchDimension(HunterDimension.from(player.dimensionKey()));
    }

    private static HunterUserPortals.Start startOf(HunterPlayerView player) {
        return player.present() ? new HunterUserPortals.Start(HunterDimension.from(player.dimensionKey()), player.x(), player.z()) : null;
    }

    boolean trailMemoryMissing() { return runtime.regions().grid() == null && branch().following(); }

    public void refresh(long tick) {
        runState().noteRouteTick(tick);
        navigation().measureTuning(settings.tuning());
        if (player.present()) ownPortals().userPortals().observe(HunterDimension.from(player.dimensionKey()), player.x(), player.z());
        if (passageZones().refresh(navigation(), session().dimension(), navigation().vd(), passageZones().crossings(), runtime.regions().grid(),
            runtime::log)) navigation().paths().invalidate();
    }

    public void refuseOffTrail(HunterGrid grid, BlockPos destination) {
        runState().noteResult("off-trail target refused");
        branch().refuseLeg();
        movement().clearTarget();
        runtime.log("OFF_TRAIL_REFUSED target=" + destination.toShortString() + " nearestTrail="
            + navigation().trailDistance(grid, session().dimension(), destination.getX() >> 4, destination.getZ() >> 4, navigation().nearestTrailReach()));
    }

    public HunterBranchRequest.Request request() { return HunterBranchRequest.current(runtime.world().server()); }

    public boolean requestDue() {
        HunterBranchRequest.Request request = request();
        if (request == null || request.state() != HunterBranchRequest.State.PLACED) return false;
        HunterBranchRequest.Reason busy = busyReason(request.intent());
        boolean occupied = busy != null && busy != HunterBranchRequest.Reason.OTHER_DIMENSION;
        HunterBranchRequest.Reason waiting = occupied ? busy : branch().following() ? null : HunterBranchRequest.Reason.NOT_FOLLOWING;
        request.waiting(waiting);
        return waiting == null;
    }

    public boolean requestReached() {
        HunterBranchRequest.Request request = request();
        return request != null && request.state() == HunterBranchRequest.State.ENGAGED && branch().following();
    }

    private HunterBranchRequest.Request engagedRequest() {
        HunterBranchRequest.Request request = request();
        return request != null && request.state() == HunterBranchRequest.State.ENGAGED ? request : null;
    }

    boolean requestUnservable() {
        HunterBranchRequest.Request request = engagedRequest();
        return request != null && servingRefusal(request) != null;
    }

    private HunterBranchRequest.Reason servingRefusal(HunterBranchRequest.Request request) {
        HunterGrid grid = runtime.regions().grid();
        return grid == null ? HunterBranchRequest.Reason.STALE : choice().requestRefusal(grid, request.intent().branchId());
    }

    public void refuseUnservableRequest() {
        HunterBranchRequest.Request request = engagedRequest();
        refuseRequest(request, servingRefusal(request));
    }

    public void answerRequest() {
        HunterBranchRequest.Request request = request();
        HunterBranchRequest.Reason refusal = requestRefusal(request.intent());
        if (refusal == null) parkForRequest(request);
        else refuseRequest(request, refusal);
    }

    private HunterBranchRequest.Reason requestRefusal(HunterBranchRequest.Intent intent) {
        HunterBranchRequest.Reason busy = busyReason(intent);
        return busy != null ? busy : branchRefusal(intent);
    }

    public String orderBusy() {
        HunterBranchRequest.Reason busy = busyReason(session().dimension());
        return busy == null ? null : busy.name();
    }

    private HunterBranchRequest.Reason busyReason(HunterBranchRequest.Intent intent) { return busyReason(intent.dimension()); }

    private HunterBranchRequest.Reason busyReason(HunterDimension target) {
        if (target != session().dimension()) return HunterBranchRequest.Reason.OTHER_DIMENSION;
        if (crossingRun().portalBusy()) return HunterBranchRequest.Reason.PORTAL_BUSY;
        if (search().active()) return HunterBranchRequest.Reason.SEARCH_ACTIVE;
        return regear().needed() ? HunterBranchRequest.Reason.REGEAR_DUE : null;
    }

    private HunterBranchRequest.Reason branchRefusal(HunterBranchRequest.Intent intent) {
        HunterGrid grid = runtime.regions().grid();
        if (grid == null || !intent.branchId().equals(grid.trailMap().owner(intent.accessCell()))) return HunterBranchRequest.Reason.STALE;
        if (intent.branchId().equals(grid.trailMap().engaged())) return HunterBranchRequest.Reason.ALREADY_FOLLOWED;
        return choice().requestRefusal(grid, intent.branchId());
    }

    public boolean requestParked() { return !choice().ledger().parkedFor(session().dimension(), HunterBranchLedger.REQUESTED).isEmpty(); }

    public boolean resumeFollowing() {
        choice().ledger().release(session().dimension(), HunterBranchLedger.REQUESTED);
        runtime.log("REQUEST_RESUMED case=" + branch().applyBranch() + " following=" + branch().following());
        return branch().following();
    }

    void refuseRequest(HunterBranchRequest.Request request, HunterBranchRequest.Reason reason) {
        boolean engaged = request.state() == HunterBranchRequest.State.ENGAGED;
        request.refuse(reason);
        if (engaged) resumeFollowing();
        runtime.log("REQUEST_REFUSED branch=" + request.intent().branchId() + " reason=" + reason);
    }

    private void parkForRequest(HunterBranchRequest.Request request) {
        request.engage();
        runtime.log("REQUEST_ENGAGED branch=" + request.intent().branchId());
        session().rememberBranch(session().dimension(), branch().branchState());
        branch().postpone(HunterBranchLedger.REQUESTED, " request=" + request.intent().branchId());
        branch().clearBranch();
    }

    public void finishRequest() {
        HunterBranchRequest.Request request = request();
        request.finish();
        runtime.log("REQUEST_DONE branch=" + request.intent().branchId() + " engaged=" + runtime.regions().grid().trailMap().engaged());
    }

    public void parkForCrossing(HunterNode node) {
        branch().postpone(HunterBranchLedger.CROSSING_NOW, " node=" + node.id());
        branch().clearBranch();
    }

    public void noteCarrotTime(long nanos) {
        HunterGrid grid = runtime.regions().grid();
        if (grid == null) return;
        grid.measurements().carrot(nanos);
        String slow = grid.measurements().slowTick(nanos, System.currentTimeMillis());
        if (slow != null) runtime.log(slow);
    }

    public void noteTiming(java.util.function.ObjLongConsumer<HunterMeasurements> note, long value) {
        HunterGrid grid = runtime.regions().grid();
        if (grid != null) note.accept(grid.measurements(), value);
    }

    public String operationPosition() {
        HunterGrid grid = runtime.regions().grid();
        return " branch=" + (grid == null ? "none" : grid.trailMap().engaged()) + " cursor=" + (grid == null ? 0 : grid.trailMap().cursor());
    }

    int escapeBudgetTicks() {
        if (branch().modernTrail() == null || branch().modernTrail().approachStart() == null) return settings.integer("transition-seconds") * 20;
        BlockPos start = branch().modernTrail().approachStart().position();
        double distance = Math.hypot(start.getX() - player.feet().getX(), start.getZ() - player.feet().getZ());
        long ticks = Math.max(1, (long) Math.ceil(20 * (distance / settings.decimal("transit-min-speed")
            + settings.integer("transit-margin-seconds"))));
        return (int) Math.min(Integer.MAX_VALUE, ticks);
    }

    boolean followerStalled() {
        return movement().nativeMode() && pilot().stalledTicks() >= settings.integer("stalled-wait-ticks");
    }

    public HunterBranchRun branch() { return branch; }

    public HunterCrossingState crossingPolicy() { return crossingState; }

    public HunterNavigation navigation() { return navigation; }

    public HunterBranchChoice choice() { return choice; }

    public HunterPilot pilot() { return pilot; }

    public HunterAcquisition acquisition() { return acquisition; }

    public HunterSelectionRun selection() { return selection; }

    public HunterLineRun lineRun() { return lineRun; }

    public HunterTrailProgressTracker trailProgressTracker() { return trailProgressTracker; }

    public HunterTrailObservation trailObservation() { return trailObservation; }

    public HunterRunState runState() { return runState; }

    public HunterRouteSession session() { return session; }

    public HunterSearchSlots search() { return search; }

    public HunterPendingCells pendingCells() { return pendingCells; }

    public EquipmentJournal journal() { return journal; }

    public HunterMovement movement() { return movement; }

    public HunterFlightRecovery flightRecovery() { return flightRecovery; }

    public HunterFlightDistance flightDistance() { return flightDistance; }

    public HunterLavaHazard lava() { return lava; }

    public HunterCrossingRun crossingRun() { return crossingRun; }

    public HunterCrossingApproach crossingApproach() { return crossingApproach; }

    public HunterPassageZones passageZones() { return passageZones; }

    public HunterSkipMemory skipMemory() { return skipMemory; }

    public HunterCrossingLearning crossingLearning() { return crossingLearning; }

    public HunterOwnPortals ownPortals() { return ownPortals; }

    public HunterPassage passage() { return passage; }

    public HunterRegear regear() { return regear; }

    public BaritoneBridge baritone() { return baritone; }
    public Outputs outputs() { return outputs; }
    public HunterPlayerView player() { return player; }
    public HunterRouteRuntime runtime() { return runtime; }
    public HunterSettings settings() { return settings; }
    public WorldReader world() { return world; }
}
