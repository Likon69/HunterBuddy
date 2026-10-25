package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.mc.FlightPlan;
import java.util.List;
import net.minecraft.util.math.BlockPos;

final class HunterFlightCarrot {
    private static final int LOWEST_GOAL_Y = 16;
    private static final int HIGHEST_GOAL_Y = 120;
    private static final long TRAIL_LOG_TICKS = 20;
    private final HunterRoute route;
    private final HunterTrailCarrot trail;
    private final HunterAirApproach approach;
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
        this.trail = trail;
        approach = new HunterAirApproach(route, () -> approachPoint);
    }

    BlockPos desired() { return desired; }

    void observe(Sensors sensors, FlightPlan plan) {
        long started = System.nanoTime();
        try {
            HunterPathResult<BlockPos> carrot = chosenCarrot(sensors, plan);
            if (carrot instanceof HunterPathResult.Ready<BlockPos> ready) desired = lavaCleared(outOfBlocks(ready.value()), sensors);
            else if (carrot instanceof HunterPathResult.None<BlockPos> none) route.noteBlockedFlight(routePoint(plan), none.reason());
        } catch (OperationFailure ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new OperationFailure(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName()));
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
        BlockPos goal = routePoint(plan);
        HunterPathResult<List<HunterGroundPoint>> result = trail.carrot(new HunterGroundPoint(sensors.x(), sensors.z()), route.heading, distance,
            new HunterGroundPoint(goal.getX() + 0.5, goal.getZ() + 0.5));
        return aimed(result, sensors, distance);
    }

    private BlockPos carrotAt(List<HunterGroundPoint> path, Sensors sensors) {
        HunterGroundPoint end = path.getLast();
        int y = Math.clamp(sensors.feetY(), LOWEST_GOAL_Y, HIGHEST_GOAL_Y);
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
        return result.map(path -> {
            lavaPath = path;
            BlockPos carrot = carrotAt(path, sensors);
            logTrailCarrot(distance, carrot);
            return carrot;
        });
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
