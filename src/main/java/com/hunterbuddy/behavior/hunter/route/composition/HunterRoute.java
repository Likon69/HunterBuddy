package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailChunks;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterLineTrails;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterForkExits;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExitRegistry;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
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
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterLeadCandidate;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterSkipMemory;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingRun;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassage;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassageZones;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterOwnPortals;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterUserPortals;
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
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchEnd;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchRun;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineRun;
import com.hunterbuddy.behavior.hunter.route.pilot.HunterPilot;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionRun;
import com.hunterbuddy.behavior.hunter.search.HunterSearchSlots;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.following.HunterTrailObservation;
import com.hunterbuddy.behavior.hunter.trail.following.HunterTrailProgressTracker;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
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
    private final HunterCrossingLearning crossingLearning;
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
        HunterPlayerView player, HunterTrailChunks trailChunks) {
        this.runtime = runtime;
        this.settings = settings;
        this.world = world;
        this.baritone = baritone;
        this.outputs = outputs;
        this.passage = passage;
        this.player = Objects.requireNonNull(player);
        search = new HunterSearchSlots(runtime::log);
        pendingCells = new HunterPendingCells(world);
        crossingState = new HunterCrossingState(settings, runtime::log);
        crossingLearning = new HunterCrossingLearning(
            new HunterKnowledge(new HunterSignalLearning(settings), new HunterCrossingCost(settings), new HunterCrossingGain(settings)),
            new HunterCrossingValue(settings));
        HunterUserPortals userPortals = new HunterUserPortals(settings, runtime::log, () -> runtime.world().arrival(), startOf(player));
        HunterCourse course = new HunterCourse();
        HunterCrossingHold hold = new HunterCrossingHold(world, runtime::log);
        runState = new HunterRunState(settings, runtime);
        session = new HunterRouteSession(runtime);
        HunterPilotPosition position = new HunterPilotPosition(runtime, settings, player, session);
        lava = new HunterLavaHazard(settings, world, runtime, player);
        flightRecovery = new HunterFlightRecovery(runState, runtime, world);
        navigation = new HunterNavigation(trailChunks, runtime, player, settings, session, runState, userPortals);
        HunterExitRegistry exits = new HunterExitRegistry(runtime::log, position::explored, session::area, session::inspectionRevision);
        exits.eras((dimension, cell) -> trailChunks.rawEra(dimension == session.dimension() ? position.grid() : null, dimension,
            HunterCell.x(cell), HunterCell.z(cell)), trailChunks::follows);
        HunterForkExits forks = new HunterForkExits(exits, runtime::log, line -> navigation.trailExclusions().towardHighway(line));
        HunterLineTrails lineTrails = new HunterLineTrails(exits, forks, runtime::log, line -> navigation.trailExclusions().permitted(line).size() == line.size());
        passageZones = new HunterPassageZones(session, navigation, runtime);
        trailProgressTracker = new HunterTrailProgressTracker(runState);
        Double startHeading = !player.present() ? null : Math.toRadians(player.yaw() + 90);
        acquisition = new HunterAcquisition(session, navigation, runtime, player.paletteChunksEnabled(), startHeading);
        branch = new HunterBranchRun(acquisition, runState, trailProgressTracker, navigation, session, player, settings, runtime, startHeading == null ? 0 : startHeading);
        choice = new HunterBranchChoice(branch, navigation, session, runState, search, player, runtime, settings, userPortals);
        skipMemory = new HunterSkipMemory(branch, choice, passageZones, hold, exits, navigation, session, player, runState,
            crossingLearning, userPortals, settings, runtime, world);
        selection = new HunterSelectionRun(choice, exits, session, runtime, player);
        ownPortals = new HunterOwnPortals(choice, skipMemory, session, navigation, player, runState, runtime, userPortals);
        movement = new HunterMovement(selection, branch, acquisition, flightRecovery, navigation, session, runState,
            search, player, world, baritone, settings, runtime, cell -> pilot().directOrderTargets(cell));
        trailObservation = new HunterTrailObservation(movement, branch, choice, course, navigation, session, runState,
            player, world, settings, runtime, crossingState);
        regear = new HunterRegear(movement, branch, hold, session, navigation, runState, player, world, outputs, journal,
            settings, runtime);
        branchControl = new HunterBranchControl(trailObservation, movement, skipMemory, choice, branch, acquisition, trailProgressTracker,
            flightRecovery, navigation, session, runState, search, crossingState, player, world, settings, runtime, this::noteBranchEnd);
        lineRun = new HunterLineRun(branchControl, lineTrails, passageZones, position, navigation, session, runState, search, player, settings, runtime, hold);
        crossingApproach = new HunterCrossingApproach(lineRun, skipMemory, passageZones, choice, branch, hold, navigation, session,
            runState, player, settings, runtime);
        crossingRun = new HunterCrossingRun(crossingApproach, ownPortals, regear, lineRun, skipMemory, passageZones, choice, branch, hold,
            passage, navigation, player, world, runtime);
        requests = new HunterBranchRequests(crossingRun, regear, branchControl, choice, branch, session, search, runtime);
        pilot = new HunterPilot(runtime, settings, player, outputs, baritone, session, runState, navigation, branch, acquisition, choice,
            search, selection, flightRecovery, movement, trailObservation, skipMemory, passageZones, lineRun, crossingRun, requests,
            branchControl, course, position, exits, forks, lineTrails, () -> HunterFreeFollow.on(this));
        sessionKeeper = new HunterSessionKeeper(session, branch, branchControl, crossingRun, acquisition, choice, flightRecovery,
            pendingCells, runState, runtime, skipMemory, passageZones, crossingLearning, lineRun, search, userPortals, pilot, selection);
        runtime.world().ignoreArrivalsWhile(crossingRun::botCrossing);
        sessionKeeper.switchDimension(HunterDimension.from(player.dimensionKey()));
    }







    private static HunterUserPortals.Start startOf(HunterPlayerView player) {
        return player.present() ? new HunterUserPortals.Start(HunterDimension.from(player.dimensionKey()), player.x(), player.z()) : null;
    }

    boolean trailMemoryMissing() { return runtime.regions().grid() == null && branch().following(); }

    public void refresh(long tick) {
        runState().noteRouteTick(tick);
        navigation().measureTuning(settings.tuning());
        if (player.present()) ownPortals().userPortals().observe(HunterDimension.from(player.dimensionKey()), player.x(), player.z());
        if (passageZones().refresh(session().dimension(), navigation().vd(), passageZones().crossings(), runtime.regions().grid(),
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

    private void noteBranchEnd(HunterBranchEnd end) { lineRun.detour().noteBranchEnd(end, () -> HunterLeadCandidate.of(this).describe(end)); }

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
