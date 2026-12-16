package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.hunter.flight.following.HunterPathBlockage;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.mc.navigation.BaritoneBridge;
import com.hunterbuddy.behavior.nodes.flight.BaritoneElytraTo;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.hunter.search.HunterSearchSlots;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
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
import java.util.function.LongPredicate;
import net.minecraft.util.math.BlockPos;

public final class HunterMovement {
    private static final int ONWARD_CELLS = 2;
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
    private final LongPredicate directTarget;

    private BlockPos target;
    private static final double YAW_TO_HEADING = 90;
    private static final double COMPLETED_COLUMN_BLOCKS = 16;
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
        HunterPathBlockage.forgetCompleted();
        arrival.reset();
        if (target() != null && !HunterBlockedMove.sameColumn(target(), goal)) clearTarget();
        flightRecovery.retargetFlight(goal);
        runtime.log("MOVE_INTENT id=" + intent.id() + " version=" + version + " kind=" + kind + " goal=" + goal.toShortString());
    }

    public boolean reached(BlockPos goal, HunterMoveKind kind) {
        begin(kind, goal);
        if (observed != null && observed.outcome() == Outcome.EXHAUSTED) {
            throw new OperationFailure(FailureCode.UNREACHABLE, "movement goal missed " + MAX_ATTEMPTS + " times: " + goal.toShortString());
        }
        boolean arrived = observed != null && observed.outcome() == Outcome.ARRIVED;
        boolean areaTransit = kind == HunterMoveKind.TRANSIT && session.area() != null;
        boolean reached = areaTransit
            ? !session.outsideArea(session.dimension(), cellOf(goal))
                && (areaExitTarget(cellOf(goal)) ? loadedAround(cellOf(goal)) : withinFlightRange(goal) || completedNear(goal))
            : arrived || arrival.reached(goal, kind);
        if (reached && !arrived && areaTransit) finishFlightPoint();
        if (reached && !arrived) observe(Outcome.ARRIVED);
        return reached;
    }

    public void missed() {
        if (intent == null) return;
        observe(++attempts >= MAX_ATTEMPTS ? Outcome.EXHAUSTED : Outcome.MISSED);
    }

    private void observe(Outcome outcome) {
        HunterGrid grid = runtime.regions().grid();
        observed = new Observation(intent, outcome, grid == null ? null : grid.trailMap().engaged(), grid == null ? 0 : grid.trailMap().cursor(), arrival.closest());
        runtime.log("MOVE_OBSERVED id=" + intent.id() + " version=" + intent.version() + " outcome=" + outcome + " branch=" + observed.branch()
            + " cursor=" + observed.cursor());
    }

    public void reset() { if (observed != null && observed.outcome() == Outcome.ARRIVED) intent = null; arrival.reset(); }
    public double closest() { return arrival.closest(); }
    Observation observed() { return observed; }

    public boolean netherRoofUnsupported() { return !session.stateRestored() && nativeMode() && !baritone.elytraAvailable(); }

    public boolean nativeMode() { return nativeProbe != null ? nativeProbe.getAsBoolean() : HunterTravelTree.nativeMode(player, session, baritone); }

    public boolean classicMode() { return !nativeMode(); }

    public void refuseOffTrail(HunterGrid grid, BlockPos destination) {
        runState.noteResult("off-trail target refused");
        branch.refuseLeg();
        clearTarget();
        runtime.log("OFF_TRAIL_REFUSED target=" + destination.toShortString() + " nearestTrail="
            + navigation.trailDistance(grid, session.dimension(), destination.getX() >> 4, destination.getZ() >> 4, navigation.nearestTrailReach()));
    }

    public void aim(long key, TickContext ctx) {
        aim(navigation.point(key, player.feet().getY()), ctx);
    }

    public void noteGoal(HunterGoalSource source, BlockPos target) {
        if (source == goalSource) return;
        goalSource = source;
        runtime.log("GOAL source=" + source + " target=" + target.getX() + "," + target.getY() + "," + target.getZ());
        if (source == HunterGoalSource.BRANCH) noteBranchGoal();
    }

    private void noteBranchGoal() {
        var grid = runtime.regions().grid();
        var map = grid == null ? null : grid.trailMap();
        var onward = map == null ? java.util.List.<Long>of() : map.onward(ONWARD_CELLS);
        String direction = onward.size() < 2 ? "none" : String.valueOf(Math.round(Math.toDegrees(Math.atan2(HunterCell.z(onward.get(1)) - HunterCell.z(onward.get(0)),
            HunterCell.x(onward.get(1)) - HunterCell.x(onward.get(0))))));
        String origin = branch.frontier() != null ? "frontier" : branch.lastKnown() != null ? "lastKnown" : "course";
        runtime.log("GOAL_BRANCH heading=" + Math.round(Math.toDegrees(branch.heading())) + " frontier=" + (branch.frontier() == null ? "none" : branch.frontier().id())
            + " cursor=" + (map == null || map.engaged() == null ? "none" : HunterCell.x(map.cursorCell()) + "," + HunterCell.z(map.cursorCell())) + " direction=" + direction
            + " source=" + origin + " lastForcedLandTick=" + HunterPathBlockage.lastComplete());
    }

    public void aim(BlockPos destination, TickContext ctx) {
        flightRecovery.checkRefusedFlight(destination);
        if (flightRecovery.blockedMove() != null && !flightRecovery.blockedMove().matches(destination)) flightRecovery.noteBlockedMove(null);
        HunterGrid grid = runtime.regions().grid();
        long cell = cellOf(destination);
        if (session.outsideArea(session.dimension(), cell)
            || session.area() != null && branch.frontierChosen() && navigation.trailExclusions().forbidden(cell)
            || !areaExitTarget(cell) && !trailAllowed(grid, destination.getX() >> 4, destination.getZ() >> 4)) {
            refuseOffTrail(grid, destination);
            return;
        }
        navigation.noteZoneUse(grid, session.dimension(), destination.getX() >> 4, destination.getZ() >> 4);
        if (navigation.publicLeg(session.dimension(), player.feet(), destination, navigation.tuning())) {
            runState.noteResult("public highway leg refused");
            branch.refuseLeg();
            target = null;
            runtime.log("PUBLIC_LEG_REFUSED target=" + destination.toShortString());
            return;
        }
        if (flightRecovery.attemptedFlightAnchor() != null
            && !flightRecovery.attemptedFlightAnchor().matches(destination)) flightRecovery.resetFlightAnchor();
        BlockPos replaced = target;
        HunterGoalSource replacedSource = goalSource;
        target = destination;
        if (search.active()) noteGoal(HunterGoalSource.SEARCH, target);
        else if (branch.frontierChosen() || acquisition.returningToAnchor() || branch.returnToTrailDue()) noteGoal(HunterGoalSource.BACKTRACK, target);
        else if (!branch.following()) noteGoal(HunterGoalSource.BRANCH, target);
        else if (facingTheLook(destination)) branch.noteEffectivelyFollowed();
        noteReplaced(replaced, replacedSource);
        ctx.bb().set(ctx.owner(), TickContext.CURRENT_TARGET, "hunter " + branch.stage() + " " + target.toShortString());
    }

    private boolean facingTheLook(BlockPos goal) {
        double toGoal = Math.atan2(goal.getZ() + 0.5 - player.z(), goal.getX() + 0.5 - player.x());
        return Math.cos(toGoal - Math.toRadians(player.yaw() + YAW_TO_HEADING)) > 0;
    }

    private void noteReplaced(BlockPos from, HunterGoalSource fromSource) {
        if (from == null || from.equals(target)) return;
        long distance = Math.round(Math.sqrt(from.getSquaredDistance(target)));
        if (distance < 16 && fromSource == goalSource) return;
        runtime.log("GOAL_REPLACED from=" + from.toShortString() + " to=" + target.toShortString() + " distance=" + distance + " was=" + fromSource + " source=" + goalSource);
    }

    public void checkFlightPath(BlockPos stepTarget) {
        flightRecovery.checkRejectedFlight(stepTarget);
        if (flightRecovery.blockedMove() == null) return;
        HunterBlockedMove blocked = flightRecovery.blockedMove();
        flightRecovery.noteBlockedMove(null);
        if (blocked.matches(stepTarget)) throw blocked.reason().failure();
    }

    public void finishFlightPoint() { flightRecovery.noteBlockedMove(null); }

    public boolean turnValid() {
        if (branch.modernTrail() == null || branch.modernTrail().turnPoint() == null || branch.lastKnown() == null) return false;
        long turn = cellOf(branch.modernTrail().turnPoint());
        double distance = Math.hypot((HunterCell.x(turn) - HunterCell.x(branch.lastKnown())) * 16.0,
            (HunterCell.z(turn) - HunterCell.z(branch.lastKnown())) * 16.0);
        return navigation.highways().distance(session.dimension(), turn) - navigation.highways().distance(session.dimension(),
            branch.lastKnown()) > 0.5 * distance;
    }

    public boolean completedNear(BlockPos goal) {
        BlockPos done = HunterPathBlockage.completedGoal();
        return done != null && Math.hypot(done.getX() - goal.getX(), done.getZ() - goal.getZ()) <= COMPLETED_COLUMN_BLOCKS
            && Math.hypot(player.x() - goal.getX(), player.z() - goal.getZ()) <= 2 * BaritoneElytraTo.ARRIVAL_RANGE;
    }

    public boolean withinFlightRange(BlockPos point) {
        double straight = Math.hypot(player.x() - point.getX(), player.z() - point.getZ());
        HunterKnownPaths.Travel travel = navigation.paths().current();
        double onPath = travel == null || travel.target() != cellOf(point) ? straight : travel.remaining(player.x() / 16, player.z() / 16) * 16;
        return straight <= BaritoneElytraTo.ARRIVAL_RANGE && onPath <= BaritoneElytraTo.ARRIVAL_RANGE;
    }

    public static long cellOf(BlockPos point) { return HunterCell.key(point.getX() >> 4, point.getZ() >> 4); }

    public double headingToward(BlockPos point) {
        return navigation.paths().onwardHeading(cellOf(point), new HunterGroundPoint(player.x() / 16, player.z() / 16));
    }

    public double onwardHeading() {
        if (target == null) return branch.frontierChosen() ? branch.frontier().heading() : branch.heading();
        return headingToward(target);
    }

    public double trailFlightDistance() {
        return settings.decimal(branch.modernTrail() != null && branch.following() ? "modern-path-distance" : "native-path-distance");
    }

    public int cruiseY(List<HunterGroundPoint> path, int feetY) {
        return HunterCruiseAltitude.cruiseY(session.dimension(), settings, world, path, feetY);
    }


    public boolean trailAllowed(HunterGrid grid, int x, int z) {
        return selection.accessing() && !navigation.trailExclusions().forbidden(HunterCell.key(x, z))
            || selection.following() && selection.contains(HunterCell.key(x, z)) && !navigation.trailExclusions().forbidden(HunterCell.key(x, z))
            || directTarget.test(HunterCell.key(x, z)) && !navigation.trailExclusions().forbidden(HunterCell.key(x, z))
            || search.active() && !search.dataUnavailable() || branch.modernTrail() != null && branch.following()
                && branch.modernTrail().unseenAllowed(branch.lastKnown(), x, z)
            || navigation.allowed(grid, session.dimension(), x, z) || grid != null && grid.trailMap().owner(HunterCell.key(x, z)) != null;
    }

    public HunterPathResult<Long> travelWaypoint(long key, String label) {
        boolean frontier = session.area() != null && branch.frontierChosen() && branch.frontier().target() == key;
        boolean outside = frontier && session.outsideArea(session.dimension(), cellOf(player.feet()));
        HunterPathResult<Long> waypoint = frontier && (outside || areaExitTarget(key))
            ? new HunterPathResult.Ready<>(key) : plannedWaypoint(key, label);
        if (frontier && waypoint instanceof HunterPathResult.None<Long> && !navigation.trailExclusions().forbidden(key)) {
            navigation.paths().forget();
            waypoint = new HunterPathResult.Ready<>(key);
        }
        if (waypoint instanceof HunterPathResult.Ready<Long> ready && ready.value() != null) {
            checkFlightPath(navigation.point(ready.value(), player.feet().getY()));
        }
        return waypoint;
    }

    private boolean loadedAround(long cell) {
        HunterGrid grid = runtime.regions().grid();
        return grid != null && !grid.touchesUnreceived(cell, neighbour -> !session.outsideArea(session.dimension(), neighbour));
    }

    private boolean areaExitTarget(long cell) {
        return session.area() != null && branch.frontierChosen()
            && HunterFrontier.isAreaExit(branch.frontier().id()) && !navigation.trailExclusions().forbidden(cell);
    }

    private HunterPathResult<Long> plannedWaypoint(long key, String label) {
        HunterGrid grid = runtime.regions().grid();
        double x = player.x() / 16;
        double z = player.z() / 16;
        long current = HunterCell.key((int) Math.floor(x), (int) Math.floor(z));
        HunterKnownPaths.Travel following = navigation.paths().current();
        boolean followingKnown = following != null && following.target() == key && following.dimension() == session.dimension();
        if (!followingKnown && grid != null && grid.trailMap().contains(current) && grid.trailMap().contains(key)) {
            HunterPathResult<List<Long>> graph = navigation.graphPath(grid, current, key);
            return graph.map(line -> line.get(Math.min(line.size() - 1, Math.max(1, (int) Math.ceil(settings.decimal("native-advance-distance") / 16)))));
        }
        HunterPathResult<HunterKnownPaths.Travel> result = navigation.paths().travel(
            new HunterPathQuery(grid, session.dimension(), new HunterGroundPoint(x, z), key));
        if (result instanceof HunterPathResult.None<HunterKnownPaths.Travel> && branch.modernTrail() != null && grid != null
            && (!navigation.knowledge(grid, session.dimension(), current).trail()
                || branch.modernTrail().view() != null && branch.modernTrail().view().state() == HunterMapView.EndState.OFF_BRANCH)) {
            branch.modernTrail().goLive();
            Long returnPoint = branch.modernTrail().recoveryTarget(grid, session.dimension(), player.x(), player.z());
            if (returnPoint != null) {
                branch.planReturnToTrail(navigation.point(returnPoint, player.feet().getY()));
                return new HunterPathResult.Ready<>(returnPoint);
            }
        }
        if (result instanceof HunterPathResult.None<HunterKnownPaths.Travel> none)
            runtime.log("TRAVEL_UNREACHABLE key=" + HunterCell.x(key) + "," + HunterCell.z(key) + " reason=" + none.reason().label());
        if (!(result instanceof HunterPathResult.Ready<HunterKnownPaths.Travel> ready)) return result.map(travel -> key);
        HunterKnownPaths.Travel travel = ready.value();
        if (travel != following) runtime.log(label + " length=" + Math.round(travel.length() * 10) / 10.0 + " straight=" + travel.straight()
            + " waypoints=" + travel.segments() + " highway=" + Math.round(navigation.paths().highwayClearance(travel)));
        Long waypoint = navigation.paths().waypoint(grid, x, z, player.feet(), navigation.tuning());
        if (waypoint != null) navigation.noteZoneUse(grid, session.dimension(), HunterCell.x(waypoint), HunterCell.z(waypoint));
        return new HunterPathResult.Ready<>(waypoint);
    }

    public FlightPlan flightPlan() { return flightPlan; }

    public BlockPos target() { return target; }

    public void installFlightPlan(FlightPlan value) { flightPlan = value; }

    public void clearTarget() { target = null; }

    public BlockPos flightTarget() { return target() == null && flightPlan() != null
        ? flightPlan().course().destination() : target(); }


    public HunterMovement(HunterSelectionRun selection, HunterBranchRun branch, HunterAcquisition acquisition,
                          HunterFlightRecovery flightRecovery, HunterNavigation navigation, HunterRouteSession session,
                          HunterRunState runState, HunterSearchSlots search, HunterPlayerView player, WorldReader world,
                          BaritoneBridge baritone, HunterSettings settings, HunterRouteRuntime runtime, LongPredicate directTarget) {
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
        this.directTarget = directTarget;
        arrival = new HunterAirArrival(this, branch, player, settings, runtime);
    }

}
