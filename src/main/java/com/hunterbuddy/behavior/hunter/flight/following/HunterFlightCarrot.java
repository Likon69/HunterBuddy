package com.hunterbuddy.behavior.hunter.flight.following;

import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirApproach;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterCruiseAltitude;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterGoalSource;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterMovement;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathReason;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathResult;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterMeasurements;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterSecondGate;
import com.hunterbuddy.behavior.hunter.route.composition.HunterFreeFollow;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterKnownPaths;
import com.hunterbuddy.behavior.hunter.spatial.HunterCellKnowledge;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.following.HunterModernTrail;
import com.hunterbuddy.behavior.hunter.trail.map.HunterMapView;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterRouteTerrain;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailCarrot;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailExclusions;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.nodes.flight.BaritoneElytraTo;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.LongPredicate;
import net.minecraft.core.BlockPos;

final class HunterFlightCarrot {
    private static final long TRAIL_LOG_TICKS = 20;
    private static final int NEAR_RETURN_PATH_CELLS = 2;
    private static final int EXCEPTION_LIMIT_TICKS = 20;
    private final HunterRoute route;
    private final HunterTrailCarrot trail;
    private final HunterFollowCarrot follow;
    private final HunterAirApproach approach;
    private final HunterCruiseAltitude altitude;
    private final HunterFlightBand band = new HunterFlightBand();
    private int exceptionTicks;
    private long lastExceptionTick = Long.MIN_VALUE;
    private FlightPlan activePlan;
    private BlockPos approachPoint;
    private BlockPos desired;
    private HunterTrailCarrot.Goal pointGoal;
    private List<HunterGroundPoint> lavaPath;
    private long trailLoggedAt = -TRAIL_LOG_TICKS;
    private long raisedLoggedAt = -TRAIL_LOG_TICKS;
    private HunterGoalSource source = HunterGoalSource.BRANCH;
    private Long returnFrom;
    private Long returnTo;
    private List<Long> returnPath;
    private long areaRevision;
    private String returnExit;
    private boolean returnKeptLogged;
    private long observedAt = Long.MIN_VALUE;
    private final HunterSecondGate second;
    private final HunterGoalPending pending;
    private String pendingReason = "no-carrot";

    HunterFlightCarrot(HunterRoute route) {
        this(route, new HunterTrailCarrot(new HunterRouteTerrain(route), () -> route.settings().decimal("native-min-carrot")));
    }

    HunterFlightCarrot(HunterRoute route, HunterTrailCarrot trail) {
        this.route = route;
        second = new HunterSecondGate(route.runState()::clockTick);
        pending = new HunterGoalPending(route.runtime()::log);
        altitude = new HunterCruiseAltitude(route.world());
        this.trail = trail;
        follow = new HunterFollowCarrot(route);
        approach = new HunterAirApproach(route, () -> approachPoint);
    }

    BlockPos desired() { return desired; }

    private void keepDesired() { if (desired != null) route.movement().noteGoal(source, desired); }

    List<HunterGroundPoint> path() { return lavaPath == null ? List.of() : lavaPath; }

    void observe(Sensors sensors, FlightPlan plan) {
        if (areaRevision != route.session().areaRevision()) {
            areaRevision = route.session().areaRevision();
            returnPath = null;
            pointGoal = null;
            observedAt = Long.MIN_VALUE;
        }
        if (observedAt == route.runState().clockTick() && Objects.equals(plan.course().destination(), desired)) return;
        observedAt = route.runState().clockTick();
        long started = System.nanoTime();
        try {
            activePlan = plan;
            long evaluating = System.nanoTime();
            route.pilot().evaluate(sensors);
            route.runState().noteTiming(HunterMeasurements::pilot, System.nanoTime() - evaluating);
            boolean following = !route.pilot().endMode();
            if (following) route.movement().clearTarget();
            if (route.session().area() != null && outsideArea(route.baritone().elytraDestination())) route.baritone().releaseElytra();
            if (!plan.course().cruiseThrough()) route.baritone().clearPathCorridor();
            long choosing = System.nanoTime();
            HunterPathResult<BlockPos> carrot = chosenCarrot(sensors, plan);
            route.runState().noteTiming(HunterMeasurements::chosen, System.nanoTime() - choosing);
            if (carrot instanceof HunterPathResult.Ready<BlockPos> ready) {
                BlockPos cleared = lavaCleared(outOfBlocks(ready.value()), sensors);
                desired = cleared;
                route.movement().noteGoal(source, desired);
            }
            else if (following || areaReturn()) desired = null;
            else {
                BlockPos target = routePoint(plan);
                if (route.movement().target() == null && (desired == null || route.outputs().completedElytra(desired)
                    && Math.hypot(sensors.x() - desired.getX(), sensors.z() - desired.getZ()) < HunterTrailCourse.BARITONE_LANDING_BLOCKS)) desired = null;
                else if (route.movement().target() != null && target != null) {
                    desired = lavaCleared(outOfBlocks(target), sensors);
                    route.movement().noteGoal(source, desired);
                }
                if (carrot instanceof HunterPathResult.None<BlockPos> none && !openFollow() && routePoint(plan) != null)
                    route.flightRecovery().noteBlockedFlight(routePoint(plan), none.reason());
            }
            desired = settle(sensors, desired, carrot, following);
            plan.course().followDestination(desired);
            route.pilot().noteGoal(desired);
            keepDesired();
            exceptionTicks = 0;
            lastExceptionTick = Long.MIN_VALUE;
        } catch (RuntimeException ex) {
            if (lastExceptionTick != route.runState().clockTick()) {
                exceptionTicks = lastExceptionTick == route.runState().clockTick() - 1 ? Math.min(EXCEPTION_LIMIT_TICKS, exceptionTicks + 1) : 1;
                lastExceptionTick = route.runState().clockTick();
                route.runtime().log("CARROT_WAIT exception=" + ex.getClass().getName() + " message=" + ex.getMessage());
            }
            if (exceptionTicks >= EXCEPTION_LIMIT_TICKS && routePoint(plan) != null) route.flightRecovery().noteBlockedFlight(routePoint(plan), HunterPathReason.UNREACHABLE);
        } finally {
            route.runState().noteCarrotTime(System.nanoTime() - started);
        }
    }

    BlockPos settle(Sensors sensors, BlockPos proposed, HunterPathResult<BlockPos> carrot, boolean following) {
        BlockPos held = route.pilot().heldDestination();
        if (outsideArea(held)) held = null;
        long tick = route.runState().clockTick();
        pending.watch(tick, held);
        BlockPos settled = following ? route.pilot().destination(proposed, sensors) : proposed;
        if (outsideArea(settled)) settled = null;
        notePending(sensors, carrot, following, held, settled);
        return settled;
    }

    private void notePending(Sensors sensors, HunterPathResult<BlockPos> carrot, boolean following, BlockPos held, BlockPos settled) {
        long tick = route.runState().clockTick();
        if (!following) pending.resolved(tick, "end-mode");
        else if (carrot instanceof HunterPathResult.Ready<BlockPos>) pending.resolved(tick, "goal");
        else {
            pending.pending(tick, pendingReason, held, settled, new HunterGoalPending.Probe() {
                @Override public boolean launched(BlockPos destination) { return route.outputs().launchedElytra(destination); }
                @Override public boolean completed(BlockPos destination) { return route.outputs().completedElytra(destination); }
                @Override public double distance(BlockPos destination) { return Math.hypot(sensors.x() - destination.getX(), sensors.z() - destination.getZ()); }
                @Override public boolean grounded() { return sensors.onGround() && !sensors.gliding(); }
            });
            pendingReason = "no-carrot";
        }
    }

    private HunterPathResult<BlockPos> chosenCarrot(Sensors sensors, FlightPlan plan) {
        boolean alongTrail = !route.pilot().endMode();
        source = route.search().active() ? HunterGoalSource.SEARCH
            : route.branch().frontierChosen() || route.acquisition().returningToAnchor() || route.branch().returnToTrailDue()
                || route.branch().modernTrail() != null && route.branch().modernTrail().returning() ? HunterGoalSource.BACKTRACK : HunterGoalSource.BRANCH;
        if (!alongTrail && route.movement().target() == null) return new HunterPathResult.Pending<>();
        return alongTrail ? alongTrail(sensors, plan) : route.crossingApproach().crossingApproachActive()
            ? new HunterPathResult.Ready<>(beyondCrossingPoint(sensors, plan)) : towardPoint(sensors, plan);
    }

    private HunterPathResult<BlockPos> alongTrail(Sensors sensors, FlightPlan plan) {
        double distance = Math.max(route.movement().trailFlightDistance(), route.settings().decimal("native-min-carrot"));
        HunterFollowGoal goal = route.pilot().path(sensors);
        if (goal == null) { pendingReason = "no-front-goal"; return new HunterPathResult.Pending<>(); }
        source = goal.source();
        List<HunterGroundPoint> path = freeFollow(goal)
            ? trail.extendedToMinimum(goal.path(), new HunterGroundPoint(sensors.x(), sensors.z())) : goal.path();
        if (route.pilot().admittedFront() && HunterTrailCarrot.endsWithin(path, new HunterGroundPoint(sensors.x(), sensors.z()), BaritoneElytraTo.ARRIVAL_RANGE)) {
            pendingReason = "front-not-extended";
            return new HunterPathResult.Pending<>();
        }
        return aimed(new HunterPathResult.Ready<>(path), sensors, distance);
    }

    private boolean freeFollow(HunterFollowGoal goal) {
        return goal.source() == HunterGoalSource.AHEAD && HunterFreeFollow.on(route);
    }

    private BlockPos carrotAt(List<HunterGroundPoint> path, Sensors sensors) {
        HunterGroundPoint end = path.getLast();
        int y = route.session().dimension() == HunterDimension.NETHER ? sensors.feetY() : route.movement().cruiseY(List.of(end), sensors.feetY());
        noteBlockage(sensors, y);
        return BlockPos.containing(end.x(), y, end.z());
    }

    private void noteBlockage(Sensors sensors, int goalY) {
        HunterGroundBelow.Floor floor = HunterGroundBelow.scan(route.world(), BlockPos.containing(sensors.x(), sensors.feetY(), sensors.z()));
        route.runtime().blockage().observe(sensors.feetY(), floor == null ? -1 : sensors.feetY() - floor.cell().getY() - 1, goalY);
    }

    private boolean outsideArea(BlockPos point) {
        return point != null && route.session().outsideArea(route.session().dimension(), HunterMovement.cellOf(point));
    }

    private boolean areaReturn() {
        return route.session().area() != null && (source == HunterGoalSource.BACKTRACK || route.pilot().returningExit() != null);
    }

    private HunterPathResult<BlockPos> towardPoint(Sensors sensors, FlightPlan plan) {
        double distance = Math.max(route.movement().trailFlightDistance(), route.settings().decimal("native-min-carrot"));
        BlockPos goal = routePoint(plan);
        HunterGrid grid = route.runtime().regions().grid();
        if (source != HunterGoalSource.BACKTRACK) returnPath = null;
        if (outsideArea(goal)) return new HunterPathResult.Pending<>();
        if (route.session().area() != null && route.branch().frontierChosen()) {
            returnPath = null;
            lavaPath = List.of(new HunterGroundPoint(sensors.x(), sensors.z()),
                new HunterGroundPoint(goal.getX() + 0.5, goal.getZ() + 0.5));
            return new HunterPathResult.Ready<>(goal);
        }
        if (source == HunterGoalSource.BACKTRACK && grid != null) {
            long to = HunterCell.key(goal.getX() >> 4, goal.getZ() >> 4);
            boolean onMap = grid.trailMap().contains(to);
            List<Long> back = onMap ? returnPathTo(grid, sensors, to) : List.of();
            if (onMap && back.isEmpty() && areaReturn()) return new HunterPathResult.Pending<>();
            if (!back.isEmpty()) {
                HunterGroundPoint here = new HunterGroundPoint(sensors.x(), sensors.z());
                dropPassedVertices(sensors);
                List<Long> ahead = returnPath;
                List<HunterGroundPoint> followed = follow.along(ahead, sensors);
                List<HunterGroundPoint> along = trail.extendedToMinimumUnlessGoalNear(followed, here,
                    new HunterGroundPoint(goal.getX() + 0.5, goal.getZ() + 0.5));
                if (areaReturn()) {
                    along = route.navigation().trailExclusions().returnPoints(along);
                    if (along.size() < 2) return new HunterPathResult.Pending<>();
                }
                logCarrotReturn(followed, ahead, goal, here);
                logCarrotGoal(followed, along, goal);
                return aimed(new HunterPathResult.Ready<>(along), sensors, distance);
            }
        }
        HunterGroundPoint point = new HunterGroundPoint(goal.getX() + 0.5, goal.getZ() + 0.5);
        if (pointGoal == null || !pointGoal.point().equals(point)) pointGoal = HunterTrailCarrot.oriented(point, route.movement().headingToward(goal), new HunterGroundPoint(sensors.x(), sensors.z()));
        HunterKnownPaths.Travel travel = route.navigation().paths().current();
        List<HunterGroundPoint> onward = travel == null ? List.of() : travel.beyondWaypoint(HunterCell.key(goal.getX() >> 4, goal.getZ() >> 4)).stream()
            .map(cell -> new HunterGroundPoint(HunterCell.x(cell) * 16.0 + 8, HunterCell.z(cell) * 16.0 + 8)).toList();
        HunterPathResult<List<HunterGroundPoint>> result = trail.toward(new HunterGroundPoint(sensors.x(), sensors.z()),
            pointGoal, distance, onward);
        return aimed(result, sensors, distance);
    }

    private List<Long> returnPathTo(HunterGrid grid, Sensors sensors, long to) {
        String reason = returnPathReason(sensors, to);
        if (reason == null) {
            if (!returnKeptLogged) {
                returnKeptLogged = true;
                route.runtime().log("RETURN_PATH kept cells=" + returnPath.size());
            }
            return returnPath;
        }
        Long from = grid.trailMap().nearestCell(new HunterGroundPoint(sensors.x() / 16, sensors.z() / 16));
        if (sameQuestion(from, to, returnFrom, returnTo, returnPath)) return returnPath;
        if (from == null || route.session().outsideArea(route.session().dimension(), from)) return List.of();
        LongPredicate forbidden = route.session().area() == null ? cell -> false : route.navigation().trailExclusions()::forbidden;
        if (!(grid.trailMap().path(from, to, forbidden) instanceof HunterPathResult.Ready<List<Long>> ready) || ready.value().isEmpty()) return List.of();
        returnPath = ready.value();
        returnFrom = from;
        returnTo = to;
        returnExit = route.pilot().returningExit();
        returnKeptLogged = false;
        route.runtime().log("RETURN_PATH recomputed reason=" + reason + " cells=" + returnPath.size());
        return returnPath;
    }

    static boolean sameQuestion(Long from, long to, Long lastFrom, Long lastTo, List<Long> path) {
        return from != null && path != null && !path.isEmpty() && from.equals(lastFrom) && lastTo != null && to == lastTo;
    }

    private void dropPassedVertices(Sensors sensors) {
        while (returnPath.size() > 1 && passedVertex(returnPath.get(0), returnPath.get(1), sensors)) returnPath = returnPath.subList(1, returnPath.size());
    }

    private static boolean passedVertex(long vertex, long next, Sensors sensors) {
        double dx = (HunterCell.x(next) - HunterCell.x(vertex)) * 16.0, dz = (HunterCell.z(next) - HunterCell.z(vertex)) * 16.0;
        return (sensors.x() - HunterCell.x(vertex) * 16.0 - 8) * dx + (sensors.z() - HunterCell.z(vertex) * 16.0 - 8) * dz > 0;
    }

    private void logCarrotReturn(List<HunterGroundPoint> followed, List<Long> ahead, BlockPos goal, HunterGroundPoint here) {
        if (!second.open()) return;
        long end = ahead.getLast();
        route.runtime().log("CARROT_RETURN points=" + followed.size() + " lastDistance=" + Math.round(here.distanceTo(followed.getLast()))
            + " pathEndToGoal=" + Math.round(Math.hypot(HunterCell.x(end) * 16.0 + 8 - goal.getX() - 0.5, HunterCell.z(end) * 16.0 + 8 - goal.getZ() - 0.5)));
    }

    private void logCarrotGoal(List<HunterGroundPoint> followed, List<HunterGroundPoint> along, BlockPos goal) {
        if (!second.open()) return;
        HunterGroundPoint target = new HunterGroundPoint(goal.getX() + 0.5, goal.getZ() + 0.5);
        route.runtime().log("CARROT_GOAL carrot=" + Math.round(along.getLast().x()) + "," + Math.round(along.getLast().z()) + " goal=" + goal.getX() + "," + goal.getZ()
            + " followedToGoal=" + Math.round(followed.getLast().distanceTo(target)) + " carrotToGoal=" + Math.round(along.getLast().distanceTo(target))
            + " decision=" + carrotDecision(followed, along, target));
    }

    private static String carrotDecision(List<HunterGroundPoint> followed, List<HunterGroundPoint> along, HunterGroundPoint target) {
        if (along.size() > followed.size() && along.getLast().distanceTo(target) < 0.01) return "goal-added-as-last-point";
        if (along.size() != followed.size()) return "extended-to-minimum";
        return HunterTrailCarrot.endsAtGoal(followed, target) ? "path-ends-at-goal" : "unchanged";
    }

    private String returnPathReason(Sensors sensors, long to) {
        if (returnPath == null || returnPath.isEmpty()) return "no-path";
        if (returnTo == null || returnTo != to) return "goal-changed";
        String exit = route.pilot().returningExit();
        if (!Objects.equals(exit, returnExit)) return "exit-changed";
        long here = HunterCell.key((int) Math.floor(sensors.x() / 16), (int) Math.floor(sensors.z() / 16));
        return returnPath.stream().anyMatch(cell -> HunterFrontPath.cellsApart(cell, here) <= NEAR_RETURN_PATH_CELLS) ? null : "left-path";
    }

    private HunterPathResult<BlockPos> aimed(HunterPathResult<List<HunterGroundPoint>> result, Sensors sensors, double distance) {
        if (!(result instanceof HunterPathResult.Ready<List<HunterGroundPoint>> ready)) return result.map(path -> desired);
        List<HunterGroundPoint> path = ready.value();
        if (route.session().area() != null) {
            path = route.navigation().trailExclusions().returnPoints(path);
            if (path.size() < 2) return new HunterPathResult.Pending<>();
        }
        if (path.isEmpty()) return new HunterPathResult.Pending<>();
        BlockPos carrot = carrotAt(path, sensors);
        lavaPath = path;
        HunterGrid grid = route.runtime().regions().grid();
        if (activePlan.course().cruiseThrough() && route.trailObservation().flyingAlongTrail() && grid != null) {
            HunterMapView view = route.branch().modernTrail().view();
            List<Long> line = route.selection().following() || view == null ? List.of() : view.flightLine(256);
            if (!route.selection().following() && view != null) line = route.branch().modernTrail().flightLine(line);
            Set<Long> corridor = new HashSet<>();
            HunterTrailExclusions exclusions = route.navigation().trailExclusions();
            for (long cell : band.cells(grid.trailMap(), line)) {
                if (!exclusions.forbidden(cell) && route.navigation().knowledge(grid, route.session().dimension(), cell).trail()) corridor.add(cell);
            }
            for (int i = 1; i < path.size(); i++) {
                HunterGroundPoint a = path.get(i - 1), b = path.get(i);
                int steps = Math.max(1, (int) Math.ceil(a.distanceTo(b) / 4));
                for (int step = 0; step <= steps; step++) {
                    double t = (double) step / steps;
                    admit(corridor, HunterCell.key((int) Math.floor((a.x() + (b.x() - a.x()) * t) / 16),
                        (int) Math.floor((a.z() + (b.z() - a.z()) * t) / 16)), grid, exclusions);
                }
                long from = HunterCell.key((int) Math.floor(a.x() / 16), (int) Math.floor(a.z() / 16));
                long to = HunterCell.key((int) Math.floor(b.x() / 16), (int) Math.floor(b.z() / 16));
                if (!exclusions.forbidden(to)) corridor.add(to);
                if (Math.abs(HunterCell.x(to) - HunterCell.x(from)) == 1 && Math.abs(HunterCell.z(to) - HunterCell.z(from)) == 1) {
                    admit(corridor, HunterCell.key(HunterCell.x(to), HunterCell.z(from)), grid, exclusions);
                    admit(corridor, HunterCell.key(HunterCell.x(from), HunterCell.z(to)), grid, exclusions);
                }
            }
            route.baritone().pathCorridor(corridor.stream().mapToLong(Long::longValue).toArray());
        } else route.baritone().clearPathCorridor();
        logTrailCarrot(Math.hypot(carrot.getX() - sensors.x(), carrot.getZ() - sensors.z()), carrot);
        return new HunterPathResult.Ready<>(carrot);
    }

    private void admit(Set<Long> corridor, long cell, HunterGrid grid, HunterTrailExclusions exclusions) {
        HunterCellKnowledge knowledge = route.navigation().knowledge(grid, route.session().dimension(), cell);
        if (!exclusions.forbidden(cell) && (knowledge.trail() || knowledge.open())) corridor.add(cell);
    }

    private boolean openFollow() {
        if (!route.trailObservation().flyingAlongTrail()) return false;
        HunterModernTrail follower = route.branch().modernTrail();
        if (follower == null) return false;
        HunterMapView view = follower.view();
        return view == null || !view.closed() || route.session().area() != null && view.state() == HunterMapView.EndState.AREA_LIMIT;
    }

    private BlockPos beyondCrossingPoint(Sensors sensors, FlightPlan plan) {
        BlockPos goal = routePoint(plan);
        lavaPath = null;
        int y = route.session().dimension() == HunterDimension.NETHER ? Math.max(64, altitude.choose(List.of(new HunterGroundPoint(goal.getX(), goal.getZ())), sensors.feetY()))
            : route.movement().cruiseY(List.of(new HunterGroundPoint(goal.getX(), goal.getZ())), sensors.feetY());
        BlockPos point = new BlockPos(goal.getX(), y, goal.getZ());
        if (approachPoint == null || approachPoint.getX() != point.getX() || approachPoint.getZ() != point.getZ()) approach.reset();
        approachPoint = point;
        approach.aim(sensors);
        return approach.destination();
    }

    private BlockPos lavaCleared(BlockPos carrot, Sensors sensors) {
        if (lavaPath == null) return carrot;
        BlockPos cleared = new BlockPos(carrot.getX(), route.lava().lavaClearance().raise(carrot.getY(), sensors.feetY(), lavaPath), carrot.getZ());
        if (cleared.getY() != carrot.getY()) logRaised(carrot, cleared, "lava");
        return cleared;
    }

    private BlockPos outOfBlocks(BlockPos carrot) {
        if (route.session().dimension() == HunterDimension.NETHER || !route.world().loaded(carrot) || open(carrot)) return carrot;
        BlockPos raised = carrot;
        while (raised.getY() < route.world().topY() && !(open(raised) && open(raised.above()))) raised = raised.above();
        logRaised(carrot, raised, "blocks");
        return raised;
    }

    private boolean open(BlockPos pos) { return route.world().state(pos).isAir(); }

    private void logRaised(BlockPos from, BlockPos to, String reason) {
        if (route.runState().clockTick() - raisedLoggedAt < TRAIL_LOG_TICKS) return;
        raisedLoggedAt = route.runState().clockTick();
        route.runtime().log("GOAL_RAISED from=" + from.toShortString() + " to=" + to.toShortString() + " reason=" + reason);
    }

    private BlockPos routePoint(FlightPlan plan) {
        if (route.movement().target() != null) {
            return route.movement().target();
        }
        if (desired != null) {
            return desired;
        }
        return plan.course().destination(); }

    private void logTrailCarrot(double distance, BlockPos carrot) {
        if (route.runState().clockTick() - trailLoggedAt < TRAIL_LOG_TICKS) return;
        if (trail.unchecked()) logCarrot("CARROT_UNCHECKED", distance, carrot);
        else if (trail.blockedAhead()) logCarrot("CARROT_BLOCKED_AHEAD", distance, carrot);
        else if (!trail.straight()) logCarrot("CARROT_ON_TRAIL", distance, carrot);
    }

    private void logCarrot(String label, double distance, BlockPos carrot) {
        trailLoggedAt = route.runState().clockTick();
        route.runtime().log(label + " distance=" + Math.round(distance) + " carrot=" + carrot.toShortString());
    }
}
