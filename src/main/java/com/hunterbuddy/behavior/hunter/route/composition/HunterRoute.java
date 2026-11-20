package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.hunter.trail.exits.HunterLineTrails;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterForkExits;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExitRegistry;
import com.hunterbuddy.behavior.hunter.route.pilot.HunterPilotPosition;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterCourse;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingHold;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBranchRequests;
import com.hunterbuddy.behavior.hunter.memory.session.HunterSessionKeeper;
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
import com.hunterbuddy.behavior.hunter.memory.regions.HunterPendingCells;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegear;
import com.hunterbuddy.behavior.hunter.route.acquisition.HunterAcquisition;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchChoice;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchControl;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchRun;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineRun;
import com.hunterbuddy.behavior.hunter.route.pilot.HunterPilot;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionRun;
import com.hunterbuddy.behavior.hunter.search.HunterSearchSlots;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.following.HunterTrailObservation;
import com.hunterbuddy.behavior.hunter.trail.following.HunterTrailProgressTracker;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterKnownPaths;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailFronts;
import com.hunterbuddy.behavior.mc.navigation.BaritoneBridge;
import com.hunterbuddy.behavior.mc.inventory.BlackboardEquipmentJournal;
import com.hunterbuddy.behavior.mc.inventory.EquipmentJournal;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.resource.Outputs;
import java.util.Objects;
import net.minecraft.util.math.BlockPos;

public final class HunterRoute {

    private final HunterBranchRun branch;
    private final HunterBranchControl branchControl;
    private final HunterBranchRequests requests;
    private final HunterAcquisition acquisition;
    private final HunterLineRun lineRun;
    private final HunterTrailProgressTracker trailProgressTracker;
    private final HunterTrailObservation trailObservation;
    private final HunterRunState runState;
    private final HunterRouteSession session;
    private final HunterSessionKeeper sessionKeeper;
    private final HunterFlightRecovery flightRecovery;
    private final HunterCrossingRun crossingRun;
    private final HunterCrossingApproach crossingApproach;
    private final HunterCrossingLearning crossingLearning = new HunterCrossingLearning();
    private final HunterRouteRuntime runtime;
    private final HunterSettings settings;
    private final WorldReader world;
    private final HunterPlayerView player;
    private final BaritoneBridge baritone;
    private final Outputs outputs;
    private final EquipmentJournal journal = new BlackboardEquipmentJournal("hunter", null);
    private final HunterNavigation navigation;
    private final HunterPilot pilot;

    private final HunterPassage passage;
    private final HunterFlightDistance flightDistance = new HunterFlightDistance();
    private final HunterRegear regear;
    private final HunterBranchChoice choice;
    private final HunterMovement movement;
    private final HunterOwnPortals ownPortals;
    private final HunterLavaHazard lava;
    private final HunterSearchSlots search;
    private final HunterPendingCells pendingCells;
    private final HunterPassageZones passageZones;

    private final HunterCrossingState crossingState;

    private final HunterSkipMemory skipMemory;

    private final HunterSelectionRun selection;

    public HunterRoute(HunterRouteRuntime runtime, HunterSettings settings, WorldReader world, BaritoneBridge baritone, Outputs outputs, HunterPassage passage,
        HunterPlayerView player, HunterNavigation navigation) {
        HunterCourse course = new HunterCourse();
        HunterPilotPosition position = new HunterPilotPosition(this);
        HunterExitRegistry exits = new HunterExitRegistry(message -> runtime().log(message), cell -> !position.touchesUnreceived(cell));
        HunterForkExits forks = new HunterForkExits(exits, message -> runtime().log(message), line -> navigation().trailExclusions().towardHighway(line));
        HunterLineTrails lineTrails = new HunterLineTrails(exits, forks, message -> runtime().log(message),
            line -> navigation().trailExclusions().permitted(line).size() == line.size());
        branch = new HunterBranchRun(this);
        branchControl = new HunterBranchControl(this);
        requests = new HunterBranchRequests(this);
        acquisition = new HunterAcquisition(this);
        lineRun = new HunterLineRun(this, lineTrails, position);
        trailProgressTracker = new HunterTrailProgressTracker(this);
        trailObservation = new HunterTrailObservation(this);
        runState = new HunterRunState(this);
        session = new HunterRouteSession(this);
        sessionKeeper = new HunterSessionKeeper(this);
        flightRecovery = new HunterFlightRecovery(this);
        HunterCrossingHold hold = new HunterCrossingHold(world, runtime::log);
        crossingRun = new HunterCrossingRun(this, hold);
        crossingApproach = new HunterCrossingApproach(this);
        pilot = new HunterPilot(this, course, position, exits, forks);
        choice = new HunterBranchChoice(this);
        movement = new HunterMovement(this);
        lava = new HunterLavaHazard(this);
        passageZones = new HunterPassageZones(this);
        selection = new HunterSelectionRun(this, exits);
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
        HunterUserPortals userPortals = new HunterUserPortals(settings, runtime::log, () -> runtime.world().arrival(), startOf(player));
        ownPortals = new HunterOwnPortals(this, userPortals);
        runtime.world().ignoreArrivalsWhile(crossingRun()::botCrossing);
        sessionKeeper().switchDimension(HunterDimension.from(player.dimensionKey()));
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

    public HunterBranchControl branchControl() { return branchControl; }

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
    public HunterSessionKeeper sessionKeeper() { return sessionKeeper; }

    public HunterBranchRequests requests() { return requests; }

}
