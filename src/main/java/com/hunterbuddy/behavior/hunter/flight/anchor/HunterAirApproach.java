package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.search.HunterSearchTree;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

public final class HunterAirApproach {
    public static final int AIR_DISTANCE = 16;
    private static final Predicate<BlockPos> UNRESTRICTED = point -> true;
    private static final int RETARGET_BLOCKS = 8;
    public static final int RETARGET_HEIGHT = 2;
    private final HunterRoute route;
    private final Supplier<BlockPos> target;
    private final boolean searchTarget;
    private final HunterApproachDirection direction = new HunterApproachDirection();
    private BlockPos destination;
    private final HunterClimbRule climbRule;
    private final Predicate<BlockPos> allowed;

    public static HunterAirApproach regear(HunterRoute route, Supplier<BlockPos> target) {
        return new HunterAirApproach(route, target, false, null, route.navigation().areaTargets()::regear);
    }

    public HunterAirApproach(HunterRoute route, Supplier<BlockPos> target) { this(route, target, false); }

    public HunterAirApproach(HunterRoute route, Supplier<BlockPos> target, boolean searchTarget) {
        this(route, target, searchTarget, null, UNRESTRICTED);
    }

    public HunterAirApproach(HunterRoute route, Supplier<BlockPos> target, HunterClimbRule climbRule) {
        this(route, target, false, climbRule, UNRESTRICTED);
    }

    private HunterAirApproach(HunterRoute route, Supplier<BlockPos> target, boolean searchTarget, HunterClimbRule climbRule, Predicate<BlockPos> allowed) {
        this.allowed = allowed;
        this.climbRule = climbRule;
        this.route = route;
        this.target = target;
        this.searchTarget = searchTarget;
    }

    public void reset() { direction.reset(target.get()); destination = null; }

    public boolean followLine(Sensors sensors) {
        if (!searchTarget || !route.lineRun().lineActive()) return true;
        if (direction.fixedForAnotherColumn(target.get())) direction.forget();
        if (distance(sensors) > route.settings().decimal("air-arrival-blocks") && !(direction.aimed() && passed(sensors))) return true;
        if (HunterSearchTree.overworldLine(route) && !sensors.gliding()) return true;
        route.lineRun().advanceLine();
        if (!route.search().targetPresent()) return false;
        direction.forget();
        return true;
    }

    public void aim(Sensors sensors) {
        BlockPos point = target.get();
        if (!allowed.test(point)) {
            destination = null;
            return;
        }
        double distance = horizontalDistance(sensors, point);
        if (HunterApproachDirection.due(direction.aimed(), direction.refined(), distance <= route.settings().decimal("native-arrival-distance"), passed(sensors))) fixDirection(sensors, point, distance);
        BlockPos carrot = carrotBeyond(point, sensors);
        BlockPos next = climbRule == null ? carrot : climbRule.goal(sensors, point, carrot, destination);
        if (!allowed.test(next)) next = point.withY(next.getY());
        if (destination == null || !allowed.test(destination) || movedEnough(next)) destination = next;
    }

    boolean targetAllowed() {
        return allowed == UNRESTRICTED || route.session().area() == null || allowed.test(target.get());
    }

    public boolean climbs() { return climbRule != null; }

    public boolean climbBlocked() { return climbRule != null && climbRule.blocked(); }

    public boolean climbRoom(Sensors sensors) { return climbRule != null && climbRule.room(sensors, target.get()); }

    public void restartAim(Sensors sensors) {
        if (climbRule != null) climbRule.restart();
        reset();
        aim(sensors);
    }

    public double heading() { return direction.aimed() ? Math.atan2(direction.z(), direction.x()) : Double.NaN; }

    public BlockPos destination() { return commanded(); }

    public BlockPos point() { return target.get(); }

    public BlockPos commanded() {
        BlockPos point = destination != null ? destination : target.get();
        return point == null || allowed.test(point) ? point : null;
    }

    public boolean dataSearchOffTrail() {
        return route.search().dataUnavailable() && !route.navigation().dataFlightLineValid(route.player().x(), route.player().z(), commanded());
    }

    public double distance(Sensors sensors) { return horizontalDistance(sensors, target.get()); }

    public double lateral(Sensors sensors) {
        BlockPos point = target.get();
        return (sensors.x() - point.getX() - 0.5) * direction.z() - (sensors.z() - point.getZ() - 0.5) * direction.x();
    }

    boolean missedCut(Sensors sensors, HunterWatchAirFlight flight) {
        return !sensors.gliding() || !targetAllowed() || passed(sensors) || flight.stopped();
    }

    public boolean passed(Sensors sensors) {
        BlockPos point = target.get();
        return destination != null && (sensors.x() - point.getX() - 0.5) * direction.x()
            + (sensors.z() - point.getZ() - 0.5) * direction.z() > 0;
    }

    public boolean passedOnItsOwnDirection(Sensors sensors) { return direction.usableFor(target.get()) && passed(sensors); }

    private static double horizontalDistance(Sensors sensors, BlockPos point) {
        return Math.hypot(point.getX() + 0.5 - sensors.x(), point.getZ() + 0.5 - sensors.z());
    }

    private void fixDirection(Sensors sensors, BlockPos point, double distance) {
        direction.fix(point, sensors.x(), sensors.z(), sensors.velocityX(), sensors.velocityZ(), distance <= route.settings().decimal("native-arrival-distance"));
    }

    private BlockPos carrotBeyond(BlockPos point, Sensors sensors) {
        double lead = Math.max(route.settings().decimal("native-path-distance"), route.settings().decimal("native-min-carrot"));
        double x = point.getX() + 0.5 + direction.x() * lead;
        double z = point.getZ() + 0.5 + direction.z() * lead;
        if (searchTarget && HunterSearchTree.overworldLine(route)) {
            BlockPos goal = BlockPos.ofFloored(x, point.getY(), z);
            return goal.withY(Math.max(point.getY(), HunterSearchTree.overworldLineHeight(route, goal)));
        }
        List<HunterGroundPoint> path = List.of(new HunterGroundPoint(sensors.x(), sensors.z()), new HunterGroundPoint(x, z));
        return BlockPos.ofFloored(x, route.lava().lavaClearance().raise(point.getY(), sensors.feetY(), path), z);
    }

    private boolean movedEnough(BlockPos carrot) {
        return Math.hypot(carrot.getX() - destination.getX(), carrot.getZ() - destination.getZ()) >= RETARGET_BLOCKS
            || Math.abs(carrot.getY() - destination.getY()) >= RETARGET_HEIGHT;
    }
}
