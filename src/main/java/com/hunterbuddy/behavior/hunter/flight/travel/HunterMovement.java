package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.mc.navigation.BaritoneBridge;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.hunter.search.HunterSearchSlots;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterFlightRecovery;
import com.hunterbuddy.behavior.hunter.route.acquisition.HunterAcquisition;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchRun;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionRun;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirArrival;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterBlockedMove;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.trail.map.HunterMapView;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterKnownPaths;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.util.math.BlockPos;

public final class HunterMovement {
    private final HunterSelectionRun selection;
    private final HunterBranchRun branch;
    private final HunterAcquisition acquisition;
    private final HunterFlightRecovery flightRecovery;
    private final HunterNavigation navigation;
    private final HunterRouteSession session;
    private final HunterRunState runState;
    private final HunterSearchSlots search;
    private final HunterPlayerView player;
    private final WorldReader world;
    private final BaritoneBridge baritone;
    private final HunterSettings settings;
    private final HunterRouteRuntime runtime;

    private BlockPos target;
    private HunterGoalSource goalSource;
    private FlightPlan flightPlan;
    private BooleanSupplier nativeProbe;

    private static final int MAX_ATTEMPTS = 3;
    enum Outcome { RUNNING, ARRIVED, MISSED, EXHAUSTED }
    record Intent(String id, long version, HunterMoveKind kind, BlockPos goal) {}
    record Observation(Intent intent, Outcome outcome, String branch, double cursor, double closest) {}
    private final HunterAirArrival arrival;
    private Intent intent;
    private Observation observed;
    private int attempts;
    private long version;


    void begin(HunterMoveKind kind, BlockPos goal) {
        if (intent != null && intent.kind() == kind && intent.goal().getX() == goal.getX() && intent.goal().getZ() == goal.getZ()) return;
        intent = new Intent(UUID.randomUUID().toString(), ++version, kind, goal.toImmutable());
        observed = null;
        attempts = 0;
        arrival.reset();
        if (this.target() != null && !HunterBlockedMove.sameColumn(this.target(), goal)) this.clearTarget();
        this.flightRecovery.retargetFlight(goal);
        this.runtime.log("MOVE_INTENT id=" + intent.id() + " version=" + version + " kind=" + kind + " goal=" + goal.toShortString());
    }

    public boolean reached(BlockPos goal, HunterMoveKind kind) {
        begin(kind, goal);
        if (observed != null && observed.outcome() == Outcome.EXHAUSTED) {
            throw new OperationFailure(FailureCode.UNREACHABLE, "movement goal missed " + MAX_ATTEMPTS + " times: " + goal.toShortString());
        }
        if (observed != null && observed.outcome() == Outcome.ARRIVED) return true;
        if (arrival.reached(goal, kind)) { observe(Outcome.ARRIVED); return true; }
        return false;
    }

    public void missed() {
        if (intent == null) return;
        observe(++attempts >= MAX_ATTEMPTS ? Outcome.EXHAUSTED : Outcome.MISSED);
    }

    private void observe(Outcome outcome) {
        HunterGrid grid = this.runtime.regions().grid();
        observed = new Observation(intent, outcome, grid == null ? null : grid.trailMap().engaged(), grid == null ? 0 : grid.trailMap().cursor(), arrival.closest());
        this.runtime.log("MOVE_OBSERVED id=" + intent.id() + " version=" + intent.version() + " outcome=" + outcome + " branch=" + observed.branch()
            + " cursor=" + observed.cursor());
    }

    public void reset() { if (observed != null && observed.outcome() == Outcome.ARRIVED) intent = null; arrival.reset(); }
    public double closest() { return arrival.closest(); }
    Observation observed() { return observed; }

    public boolean netherRoofUnsupported() { return !this.session.stateRestored() && nativeMode() && !this.baritone.elytraAvailable(); }

    public boolean nativeMode() { return nativeProbe != null ? nativeProbe.getAsBoolean() : HunterTravelTree.nativeMode(this.player, this.session, this.baritone); }

    public boolean classicMode() { return !nativeMode(); }

    public void refuseOffTrail(HunterGrid grid, BlockPos destination) {
        this.runState.noteResult("off-trail target refused");
        this.branch.refuseLeg();
        this.clearTarget();
        this.runtime.log("OFF_TRAIL_REFUSED target=" + destination.toShortString() + " nearestTrail="
            + this.navigation.trailDistance(grid, this.session.dimension(), destination.getX() >> 4, destination.getZ() >> 4, this.navigation.nearestTrailReach()));
    }

    public void aim(long key, TickContext ctx) {
        aim(this.navigation.point(key, this.player.feet().getY()), ctx);
    }

    public void noteGoal(HunterGoalSource source, BlockPos target) {
        if (source == goalSource) return;
        goalSource = source;
        this.runtime.log("GOAL source=" + source + " target=" + target.getX() + "," + target.getY() + "," + target.getZ());
    }

    public void aim(BlockPos destination, TickContext ctx) {
        this.flightRecovery.checkRefusedFlight(destination);
        if (this.flightRecovery.blockedMove() != null && !this.flightRecovery.blockedMove().matches(destination)) this.flightRecovery.noteBlockedMove(null);
        HunterGrid grid = this.runtime.regions().grid();
        if (!this.trailAllowed(grid, destination.getX() >> 4, destination.getZ() >> 4)) {
            refuseOffTrail(grid, destination);
            return;
        }
        this.navigation.noteZoneUse(grid, this.session.dimension(), destination.getX() >> 4, destination.getZ() >> 4);
        if (this.navigation.publicLeg(this.session.dimension(), this.player.feet(), destination, this.navigation.tuning())) {
            this.runState.noteResult("public highway leg refused");
            this.branch.refuseLeg();
            target = null;
            this.runtime.log("PUBLIC_LEG_REFUSED target=" + destination.toShortString());
            return;
        }
        if (this.flightRecovery.attemptedFlightAnchor() != null
            && !this.flightRecovery.attemptedFlightAnchor().matches(destination)) this.flightRecovery.resetFlightAnchor();
        target = destination;
        if (this.search.active()) noteGoal(HunterGoalSource.SEARCH, target);
        else if (this.branch.frontierChosen() || this.acquisition.returningToAnchor() || this.branch.returnToTrailDue()) noteGoal(HunterGoalSource.BACKTRACK, target);
        else if (!this.branch.following()) noteGoal(HunterGoalSource.BRANCH, target);
        ctx.bb().set(ctx.owner(), TickContext.CURRENT_TARGET, "hunter " + this.branch.stage() + " " + target.toShortString());
    }

    public void checkFlightPath(BlockPos stepTarget) {
        this.flightRecovery.checkRejectedFlight(stepTarget);
        if (this.flightRecovery.blockedMove() == null) return;
        HunterBlockedMove blocked = this.flightRecovery.blockedMove();
        this.flightRecovery.noteBlockedMove(null);
        if (blocked.matches(stepTarget)) throw blocked.reason().failure();
    }

    public void finishFlightPoint() { this.flightRecovery.noteBlockedMove(null); }

    public boolean turnValid() {
        if (this.branch.modernTrail() == null || this.branch.modernTrail().turnPoint() == null || this.branch.lastKnown() == null) return false;
        long turn = cellOf(this.branch.modernTrail().turnPoint());
        double distance = Math.hypot((HunterCell.x(turn) - HunterCell.x(this.branch.lastKnown())) * 16.0,
            (HunterCell.z(turn) - HunterCell.z(this.branch.lastKnown())) * 16.0);
        return this.navigation.highways().distance(this.session.dimension(), turn) - this.navigation.highways().distance(this.session.dimension(),
            this.branch.lastKnown()) > 0.5 * distance;
    }

    public static long cellOf(BlockPos point) { return HunterCell.key(point.getX() >> 4, point.getZ() >> 4); }

    public double onwardHeading() {
        if (target == null) return this.branch.frontierChosen() ? this.branch.frontier().heading() : this.branch.heading();
        return this.navigation.paths().onwardHeading(cellOf(target), new HunterGroundPoint(this.player.x() / 16, this.player.z() / 16));
    }

    public double trailFlightDistance() {
        return this.settings.decimal(this.branch.modernTrail() != null && this.branch.following() ? "modern-path-distance" : "native-path-distance");
    }

    public int cruiseY(List<HunterGroundPoint> path, int feetY) {
        return HunterCruiseAltitude.cruiseY(this.session.dimension(), this.settings, this.world, path, feetY);
    }


    public boolean trailAllowed(HunterGrid grid, int x, int z) {
        return this.selection.following() && this.selection.contains(HunterCell.key(x, z)) && !this.navigation.trailExclusions().forbidden(HunterCell.key(x, z))
            || this.search.active() && !this.search.dataUnavailable() || this.branch.modernTrail() != null && this.branch.following()
                && this.branch.modernTrail().unseenAllowed(this.branch.lastKnown(), x, z)
            || this.navigation.allowed(grid, this.session.dimension(), x, z) || grid != null && grid.trailMap().owner(HunterCell.key(x, z)) != null;
    }

    public HunterPathResult<Long> travelWaypoint(long key, String label) {
        HunterPathResult<Long> waypoint = plannedWaypoint(key, label);
        if (waypoint instanceof HunterPathResult.Ready<Long> ready && ready.value() != null) {
            checkFlightPath(this.navigation.point(ready.value(), this.player.feet().getY()));
        }
        return waypoint;
    }

    private HunterPathResult<Long> plannedWaypoint(long key, String label) {
        HunterGrid grid = this.runtime.regions().grid();
        double x = this.player.x() / 16;
        double z = this.player.z() / 16;
        long current = HunterCell.key((int) Math.floor(x), (int) Math.floor(z));
        if (grid != null && grid.trailMap().contains(current) && grid.trailMap().contains(key)) {
            HunterPathResult<List<Long>> graph = this.navigation.graphPath(grid, current, key);
            return graph.map(line -> line.get(Math.min(line.size() - 1, Math.max(1, (int) Math.ceil(this.settings.decimal("native-advance-distance") / 16)))));
        }
        HunterKnownPaths.Travel previous = this.navigation.paths().current();
        HunterPathResult<HunterKnownPaths.Travel> result = this.navigation.paths().travel(
            new HunterPathQuery(grid, this.session.dimension(), new HunterGroundPoint(x, z), key));
        if (result instanceof HunterPathResult.None<HunterKnownPaths.Travel> && this.branch.modernTrail() != null && grid != null
            && (!this.navigation.knowledge(grid, this.session.dimension(), current).trail()
                || this.branch.modernTrail().view() != null && this.branch.modernTrail().view().state() == HunterMapView.EndState.OFF_BRANCH)) {
            this.branch.modernTrail().goLive();
            Long returnPoint = this.branch.modernTrail().recoveryTarget(grid, this.session.dimension(), this.navigation, this.player.x(), this.player.z());
            if (returnPoint != null) {
                this.branch.planReturnToTrail(this.navigation.point(returnPoint, this.player.feet().getY()));
                return new HunterPathResult.Ready<>(returnPoint);
            }
        }
        if (result instanceof HunterPathResult.None<HunterKnownPaths.Travel> none)
            this.runtime.log("TRAVEL_UNREACHABLE key=" + HunterCell.x(key) + "," + HunterCell.z(key) + " reason=" + none.reason().label());
        if (!(result instanceof HunterPathResult.Ready<HunterKnownPaths.Travel> ready)) return result.map(travel -> key);
        HunterKnownPaths.Travel travel = ready.value();
        if (travel != previous) this.runtime.log(label + " length=" + Math.round(travel.length() * 10) / 10.0 + " straight=" + travel.straight()
            + " waypoints=" + travel.segments() + " highway=" + Math.round(this.navigation.paths().highwayClearance(travel)));
        Long waypoint = this.navigation.paths().waypoint(grid, x, z, this.player.feet(), this.navigation.tuning());
        if (waypoint != null) this.navigation.noteZoneUse(grid, this.session.dimension(), HunterCell.x(waypoint), HunterCell.z(waypoint));
        return new HunterPathResult.Ready<>(waypoint);
    }

    public FlightPlan flightPlan() { return flightPlan; }

    public BlockPos target() { return target; }

    public void installFlightPlan(FlightPlan value) { flightPlan = value; }

    public void clearTarget() { target = null; }

    public BlockPos flightTarget() { return this.target() == null && this.flightPlan() != null
        ? this.flightPlan().course().destination() : this.target(); }


    public HunterMovement(HunterSelectionRun selection, HunterBranchRun branch, HunterAcquisition acquisition,
                          HunterFlightRecovery flightRecovery, HunterNavigation navigation, HunterRouteSession session,
                          HunterRunState runState, HunterSearchSlots search, HunterPlayerView player, WorldReader world,
                          BaritoneBridge baritone, HunterSettings settings, HunterRouteRuntime runtime) {
        this.selection = selection;
        this.branch = branch;
        this.acquisition = acquisition;
        this.flightRecovery = flightRecovery;
        this.navigation = navigation;
        this.session = session;
        this.runState = runState;
        this.search = search;
        this.player = player;
        this.world = world;
        this.baritone = baritone;
        this.settings = settings;
        this.runtime = runtime;
        arrival = new HunterAirArrival(this, branch, player, settings, runtime);
    }

}
