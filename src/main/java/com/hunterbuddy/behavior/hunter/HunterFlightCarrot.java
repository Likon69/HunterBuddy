package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.mc.FlightPlan;
import java.util.List;
import net.minecraft.util.math.BlockPos;

final class HunterFlightCarrot {
    private static final int LOWEST_GOAL_Y = 16;
    private static final int HIGHEST_GOAL_Y = 120;
    private static final long TRAIL_LOG_TICKS = 20;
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

    HunterFlightCarrot(HunterRoute route) {
        this(route, new HunterTrailCarrot(new HunterRouteTerrain(route), () -> route.settings.decimal("native-min-carrot")));
    }

    HunterFlightCarrot(HunterRoute route, HunterTrailCarrot trail) {
        this.route = route;
        altitude = new HunterCruiseAltitude(route.world);
        this.trail = trail;
        follow = new HunterFollowCarrot(route);
        approach = new HunterAirApproach(route, () -> approachPoint);
    }

    BlockPos desired() { return desired; }

    void observe(Sensors sensors, FlightPlan plan) {
        long started = System.nanoTime();
        try {
            activePlan = plan;
            if (!plan.cruiseThrough) route.baritone.clearPathCorridor();
            HunterPathResult<BlockPos> carrot = chosenCarrot(sensors, plan);
            if (carrot instanceof HunterPathResult.Ready<BlockPos> ready) {
                BlockPos cleared = lavaCleared(outOfBlocks(ready.value()), sensors);
                desired = cleared;
            }
            else if (carrot instanceof HunterPathResult.None<BlockPos> none && !openFollow() && routePoint(plan) != null) route.noteBlockedFlight(routePoint(plan), none.reason());
            exceptionTicks = 0;
            lastExceptionTick = Long.MIN_VALUE;
        } catch (RuntimeException ex) {
            if (lastExceptionTick != route.clockTick) {
                exceptionTicks = lastExceptionTick == route.clockTick - 1 ? Math.min(EXCEPTION_LIMIT_TICKS, exceptionTicks + 1) : 1;
                lastExceptionTick = route.clockTick;
                route.runtime.log("CARROT_WAIT exception=" + ex.getClass().getName() + " message=" + ex.getMessage());
            }
            if (exceptionTicks >= EXCEPTION_LIMIT_TICKS && routePoint(plan) != null) route.noteBlockedFlight(routePoint(plan), HunterPathReason.UNREACHABLE);
        } finally {
            route.noteCarrotTime(System.nanoTime() - started);
        }
    }

    private HunterPathResult<BlockPos> chosenCarrot(Sensors sensors, FlightPlan plan) {
        boolean alongTrail = route.flyingAlongTrail();
        return alongTrail ? alongTrail(sensors, plan) : route.crossingApproachActive()
            ? new HunterPathResult.Ready<>(beyondCrossingPoint(sensors, plan)) : towardPoint(sensors, plan);
    }

    private HunterPathResult<BlockPos> alongTrail(Sensors sensors, FlightPlan plan) {
        double distance = Math.max(route.trailFlightDistance(), route.settings.decimal("native-min-carrot"));
        HunterPathResult<List<HunterGroundPoint>> result = follow.path(sensors);
        return aimed(result, sensors, distance);
    }

    private BlockPos carrotAt(List<HunterGroundPoint> path, Sensors sensors) {
        HunterGroundPoint end = path.getLast();
        int y = activePlan.cruiseThrough && route.dimension() == HunterDimension.NETHER ? altitude.choose(path, sensors.feetY()) : Math.clamp(sensors.feetY(), LOWEST_GOAL_Y, HIGHEST_GOAL_Y);
        return BlockPos.ofFloored(end.x(), y, end.z());
    }

    private HunterPathResult<BlockPos> towardPoint(Sensors sensors, FlightPlan plan) {
        double distance = Math.max(route.trailFlightDistance(), route.settings.decimal("native-min-carrot"));
        BlockPos goal = routePoint(plan);
        HunterGroundPoint point = new HunterGroundPoint(goal.getX() + 0.5, goal.getZ() + 0.5);
        if (pointGoal == null || !pointGoal.point().equals(point)) pointGoal = new HunterTrailCarrot.Goal(point, route.onwardHeading());
        HunterPathResult<List<HunterGroundPoint>> result = trail.toward(new HunterGroundPoint(sensors.x(), sensors.z()),
            pointGoal, distance);
        return aimed(result, sensors, distance);
    }

    private HunterPathResult<BlockPos> aimed(HunterPathResult<List<HunterGroundPoint>> result, Sensors sensors, double distance) {
        if (!(result instanceof HunterPathResult.Ready<List<HunterGroundPoint>> ready)) return result.map(path -> desired);
        List<HunterGroundPoint> path = ready.value();
        if (path.isEmpty()) return new HunterPathResult.Pending<>();
        BlockPos carrot = carrotAt(path, sensors);
        lavaPath = path;
        HunterGrid grid = route.runtime.regions().grid();
        if (activePlan.cruiseThrough && route.dimension() == HunterDimension.NETHER && route.flyingAlongTrail() && grid != null) {
            route.baritone.pathCorridor(band.cells(grid.trailMap, follow.extension()));
        } else route.baritone.clearPathCorridor();
        logTrailCarrot(distance, carrot);
        return new HunterPathResult.Ready<>(carrot);
    }

    private boolean openFollow() {
        if (!route.flyingAlongTrail()) return false;
        HunterModernTrail follower = route.modernTrail;
        return follower != null && (follower.advancingUnseen() || follower.view() == null || !follower.view().closed());
    }

    private BlockPos beyondCrossingPoint(Sensors sensors, FlightPlan plan) {
        BlockPos goal = routePoint(plan);
        lavaPath = null;
        BlockPos point = new BlockPos(goal.getX(), Math.clamp(sensors.feetY(), LOWEST_GOAL_Y, HIGHEST_GOAL_Y), goal.getZ());
        if (approachPoint == null || approachPoint.getX() != point.getX() || approachPoint.getZ() != point.getZ()) approach.reset();
        approachPoint = point;
        approach.aim(sensors);
        return approach.destination();
    }

    private BlockPos lavaCleared(BlockPos carrot, Sensors sensors) {
        return lavaPath == null ? carrot : new BlockPos(carrot.getX(), route.lavaClearance.raise(carrot.getY(), sensors.feetY(), lavaPath), carrot.getZ());
    }

    private BlockPos outOfBlocks(BlockPos carrot) {
        if (!route.world.loaded(carrot) || open(carrot)) return carrot;
        BlockPos raised = carrot;
        while (raised.getY() < HIGHEST_GOAL_Y && !(open(raised) && open(raised.up()))) raised = raised.up();
        logRaised(carrot, raised);
        return raised;
    }

    private boolean open(BlockPos pos) { return route.world.state(pos).isAir(); }

    private void logRaised(BlockPos from, BlockPos to) {
        if (route.clockTick - raisedLoggedAt < TRAIL_LOG_TICKS) return;
        raisedLoggedAt = route.clockTick;
        route.runtime.log("GOAL_RAISED from=" + from.toShortString() + " to=" + to.toShortString());
    }

    private BlockPos routePoint(FlightPlan plan) { return route.target != null ? route.target : plan.destination; }

    private void logTrailCarrot(double distance, BlockPos carrot) {
        if (route.clockTick - trailLoggedAt < TRAIL_LOG_TICKS) return;
        if (trail.unchecked()) logCarrot("CARROT_UNCHECKED", distance, carrot);
        else if (trail.blockedAhead()) logCarrot("CARROT_BLOCKED_AHEAD", distance, carrot);
        else if (!trail.straight()) logCarrot("CARROT_ON_TRAIL", distance, carrot);
    }

    private void logCarrot(String label, double distance, BlockPos carrot) {
        trailLoggedAt = route.clockTick;
        route.runtime.log(label + " distance=" + Math.round(distance) + " carrot=" + carrot.toShortString());
    }
}
