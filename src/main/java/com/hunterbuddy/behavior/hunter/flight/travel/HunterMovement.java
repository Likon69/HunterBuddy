package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirArrival;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterBlockedMove;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.trail.map.HunterMapView;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterKnownPaths;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.util.math.BlockPos;

public final class HunterMovement {
    private BlockPos target;
    private HunterGoalSource goalSource;
    private FlightPlan flightPlan;
    private BooleanSupplier nativeProbe;

    private static final int MAX_ATTEMPTS = 3;
    enum Outcome { RUNNING, ARRIVED, MISSED, EXHAUSTED }
    record Intent(String id, long version, HunterMoveKind kind, BlockPos goal) {}
    record Observation(Intent intent, Outcome outcome, String branch, double cursor, double closest) {}
    private final HunterRoute route;
    private final HunterAirArrival arrival;
    private Intent intent;
    private Observation observed;
    private int attempts;
    private long version;

    public HunterMovement(HunterRoute route) { this.route = route; arrival = new HunterAirArrival(this, route.branch(), route.player(), route.settings(), route.runtime()); }

    void begin(HunterMoveKind kind, BlockPos goal) {
        if (intent != null && intent.kind() == kind && intent.goal().getX() == goal.getX() && intent.goal().getZ() == goal.getZ()) return;
        intent = new Intent(UUID.randomUUID().toString(), ++version, kind, goal.toImmutable());
        observed = null;
        attempts = 0;
        arrival.reset();
        if (route.movement().target() != null && !HunterBlockedMove.sameColumn(route.movement().target(), goal)) route.movement().clearTarget();
        route.flightRecovery().retargetFlight(goal);
        route.runtime().log("MOVE_INTENT id=" + intent.id() + " version=" + version + " kind=" + kind + " goal=" + goal.toShortString());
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
        HunterGrid grid = route.runtime().regions().grid();
        observed = new Observation(intent, outcome, grid == null ? null : grid.trailMap().engaged(), grid == null ? 0 : grid.trailMap().cursor(), arrival.closest());
        route.runtime().log("MOVE_OBSERVED id=" + intent.id() + " version=" + intent.version() + " outcome=" + outcome + " branch=" + observed.branch()
            + " cursor=" + observed.cursor());
    }

    public void reset() { if (observed != null && observed.outcome() == Outcome.ARRIVED) intent = null; arrival.reset(); }
    public double closest() { return arrival.closest(); }
    Observation observed() { return observed; }

    public boolean netherRoofUnsupported() { return !route.session().stateRestored() && nativeMode() && !route.baritone().elytraAvailable(); }

    public boolean nativeMode() { return nativeProbe != null ? nativeProbe.getAsBoolean() : HunterTravelTree.nativeMode(route.player(), route.session(), route.baritone()); }

    public boolean classicMode() { return !nativeMode(); }

    public void refuseOffTrail(HunterGrid grid, BlockPos destination) {
        route.runState().noteResult("off-trail target refused");
        route.branch().refuseLeg();
        route.movement().clearTarget();
        route.runtime().log("OFF_TRAIL_REFUSED target=" + destination.toShortString() + " nearestTrail="
            + route.navigation().trailDistance(grid, route.session().dimension(), destination.getX() >> 4, destination.getZ() >> 4, route.navigation().nearestTrailReach()));
    }

    public void aim(long key, TickContext ctx) {
        aim(route.navigation().point(key, route.player().feet().getY()), ctx);
    }

    public void noteGoal(HunterGoalSource source, BlockPos target) {
        if (source == goalSource) return;
        goalSource = source;
        route.runtime().log("GOAL source=" + source + " target=" + target.getX() + "," + target.getY() + "," + target.getZ());
    }

    public void aim(BlockPos destination, TickContext ctx) {
        route.flightRecovery().checkRefusedFlight(destination);
        if (route.flightRecovery().blockedMove() != null && !route.flightRecovery().blockedMove().matches(destination)) route.flightRecovery().noteBlockedMove(null);
        HunterGrid grid = route.runtime().regions().grid();
        if (!route.movement().trailAllowed(grid, destination.getX() >> 4, destination.getZ() >> 4)) {
            refuseOffTrail(grid, destination);
            return;
        }
        route.navigation().noteZoneUse(grid, route.session().dimension(), destination.getX() >> 4, destination.getZ() >> 4);
        if (route.navigation().publicLeg(route.session().dimension(), route.player().feet(), destination, route.navigation().tuning())) {
            route.runState().noteResult("public highway leg refused");
            route.branch().refuseLeg();
            target = null;
            route.runtime().log("PUBLIC_LEG_REFUSED target=" + destination.toShortString());
            return;
        }
        if (route.flightRecovery().attemptedFlightAnchor() != null
            && !route.flightRecovery().attemptedFlightAnchor().matches(destination)) route.flightRecovery().resetFlightAnchor();
        target = destination;
        if (route.search().active()) noteGoal(HunterGoalSource.SEARCH, target);
        else if (route.branch().frontierChosen() || route.acquisition().returningToAnchor() || route.branch().returnToTrailDue()) noteGoal(HunterGoalSource.BACKTRACK, target);
        else if (!route.branch().following()) noteGoal(HunterGoalSource.BRANCH, target);
        ctx.bb().set(ctx.owner(), TickContext.CURRENT_TARGET, "hunter " + route.branch().stage() + " " + target.toShortString());
    }

    public void checkFlightPath(BlockPos stepTarget) {
        route.flightRecovery().checkRejectedFlight(stepTarget);
        if (route.flightRecovery().blockedMove() == null) return;
        HunterBlockedMove blocked = route.flightRecovery().blockedMove();
        route.flightRecovery().noteBlockedMove(null);
        if (blocked.matches(stepTarget)) throw blocked.reason().failure();
    }

    public void finishFlightPoint() { route.flightRecovery().noteBlockedMove(null); }

    public boolean turnValid() {
        if (route.branch().modernTrail() == null || route.branch().modernTrail().turnPoint() == null || route.branch().lastKnown() == null) return false;
        long turn = cellOf(route.branch().modernTrail().turnPoint());
        double distance = Math.hypot((HunterCell.x(turn) - HunterCell.x(route.branch().lastKnown())) * 16.0,
            (HunterCell.z(turn) - HunterCell.z(route.branch().lastKnown())) * 16.0);
        return route.navigation().highways().distance(route.session().dimension(), turn) - route.navigation().highways().distance(route.session().dimension(),
            route.branch().lastKnown()) > 0.5 * distance;
    }

    public static long cellOf(BlockPos point) { return HunterCell.key(point.getX() >> 4, point.getZ() >> 4); }

    public double onwardHeading() {
        if (target == null) return route.branch().frontierChosen() ? route.branch().frontier().heading() : route.branch().heading();
        return route.navigation().paths().onwardHeading(cellOf(target), new HunterGroundPoint(route.player().x() / 16, route.player().z() / 16));
    }

    public double trailFlightDistance() {
        return route.settings().decimal(route.branch().modernTrail() != null && route.branch().following() ? "modern-path-distance" : "native-path-distance");
    }

    public int cruiseY(List<HunterGroundPoint> path, int feetY) {
        return HunterCruiseAltitude.cruiseY(route.session().dimension(), route.settings(), route.world(), path, feetY);
    }


    public boolean trailAllowed(HunterGrid grid, int x, int z) {
        return route.selection().following() && route.selection().contains(HunterCell.key(x, z)) && !route.navigation().trailExclusions().forbidden(HunterCell.key(x, z))
            || route.search().active() && !route.search().dataUnavailable() || route.branch().modernTrail() != null && route.branch().following()
                && route.branch().modernTrail().unseenAllowed(route, x, z)
            || route.navigation().allowed(grid, route.session().dimension(), x, z) || grid != null && grid.trailMap().owner(HunterCell.key(x, z)) != null;
    }

    public HunterPathResult<Long> travelWaypoint(long key, String label) {
        HunterPathResult<Long> waypoint = plannedWaypoint(key, label);
        if (waypoint instanceof HunterPathResult.Ready<Long> ready && ready.value() != null) {
            checkFlightPath(route.navigation().point(ready.value(), route.player().feet().getY()));
        }
        return waypoint;
    }

    private HunterPathResult<Long> plannedWaypoint(long key, String label) {
        HunterGrid grid = route.runtime().regions().grid();
        double x = route.player().x() / 16;
        double z = route.player().z() / 16;
        long current = HunterCell.key((int) Math.floor(x), (int) Math.floor(z));
        if (grid != null && grid.trailMap().contains(current) && grid.trailMap().contains(key)) {
            HunterPathResult<List<Long>> graph = route.navigation().graphPath(grid, current, key);
            return graph.map(line -> line.get(Math.min(line.size() - 1, Math.max(1, (int) Math.ceil(route.settings().decimal("native-advance-distance") / 16)))));
        }
        HunterKnownPaths.Travel previous = route.navigation().paths().current();
        HunterPathResult<HunterKnownPaths.Travel> result = route.navigation().paths().travel(
            new HunterPathQuery(grid, route.session().dimension(), new HunterGroundPoint(x, z), key));
        if (result instanceof HunterPathResult.None<HunterKnownPaths.Travel> && route.branch().modernTrail() != null && grid != null
            && (!route.navigation().knowledge(grid, route.session().dimension(), current).trail()
                || route.branch().modernTrail().view() != null && route.branch().modernTrail().view().state() == HunterMapView.EndState.OFF_BRANCH)) {
            route.branch().modernTrail().route(route);
            Long returnPoint = route.branch().modernTrail().recoveryTarget(grid, route.session().dimension(), route.navigation(), route.player().x(), route.player().z());
            if (returnPoint != null) {
                route.branch().planReturnToTrail(route.navigation().point(returnPoint, route.player().feet().getY()));
                return new HunterPathResult.Ready<>(returnPoint);
            }
        }
        if (result instanceof HunterPathResult.None<HunterKnownPaths.Travel> none)
            route.runtime().log("TRAVEL_UNREACHABLE key=" + HunterCell.x(key) + "," + HunterCell.z(key) + " reason=" + none.reason().label());
        if (!(result instanceof HunterPathResult.Ready<HunterKnownPaths.Travel> ready)) return result.map(travel -> key);
        HunterKnownPaths.Travel travel = ready.value();
        if (travel != previous) route.runtime().log(label + " length=" + Math.round(travel.length() * 10) / 10.0 + " straight=" + travel.straight()
            + " waypoints=" + travel.segments() + " highway=" + Math.round(route.navigation().paths().highwayClearance(travel)));
        Long waypoint = route.navigation().paths().waypoint(grid, x, z, route.player().feet(), route.navigation().tuning());
        if (waypoint != null) route.navigation().noteZoneUse(grid, route.session().dimension(), HunterCell.x(waypoint), HunterCell.z(waypoint));
        return new HunterPathResult.Ready<>(waypoint);
    }

    public FlightPlan flightPlan() { return flightPlan; }

    public BlockPos target() { return target; }

    public void installFlightPlan(FlightPlan value) { flightPlan = value; }

    public void clearTarget() { target = null; }

    public BlockPos flightTarget() { return route.movement().target() == null && route.movement().flightPlan() != null
        ? route.movement().flightPlan().course().destination() : route.movement().target(); }

}
