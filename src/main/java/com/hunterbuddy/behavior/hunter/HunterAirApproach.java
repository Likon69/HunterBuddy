package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Sensors;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

final class HunterAirApproach {
    static final int AIR_DISTANCE = 16;
    private static final int RETARGET_BLOCKS = 8;
    static final int RETARGET_HEIGHT = 2;
    private final HunterRoute route;
    private final Supplier<BlockPos> target;
    private final boolean searchTarget;
    private double directionX;
    private double directionZ;
    private boolean aimed;
    private boolean refined;
    private BlockPos destination;

    HunterAirApproach(HunterRoute route, Supplier<BlockPos> target) { this(route, target, false); }

    HunterAirApproach(HunterRoute route, Supplier<BlockPos> target, boolean searchTarget) {
        this.route = route;
        this.target = target;
        this.searchTarget = searchTarget;
    }

    void reset() { aimed = false; refined = false; destination = null; }

    boolean followLine(Sensors sensors) {
        if (!searchTarget || !route.lineActive() || distance(sensors) > route.settings.decimal("air-arrival-blocks") && !passed(sensors)) return true;
        if (HunterSearchTree.overworldLine(route) && !sensors.gliding()) return true;
        route.advanceLine();
        if (!route.search.targetPresent()) return false;
        aimed = false;
        refined = false;
        return true;
    }

    void aim(Sensors sensors) {
        BlockPos point = target.get();
        double distance = horizontalDistance(sensors, point);
        if (!aimed || !refined && distance <= route.settings.decimal("native-arrival-distance")) fixDirection(sensors, point, distance);
        BlockPos carrot = carrotBeyond(point, sensors);
        if (destination == null || movedEnough(carrot)) destination = carrot;
    }

    BlockPos destination() { return Objects.requireNonNull(destination, "air approach is not aimed"); }

    BlockPos point() { return target.get(); }

    BlockPos commanded() { return destination != null ? destination : target.get(); }

    boolean dataSearchOffTrail() {
        return route.search.dataUnavailable() && !route.dataFlightLineValid(route.player.x(), route.player.z(), commanded());
    }

    double distance(Sensors sensors) { return horizontalDistance(sensors, target.get()); }

    double lateral(Sensors sensors) {
        BlockPos point = target.get();
        return (sensors.x() - point.getX() - 0.5) * directionZ - (sensors.z() - point.getZ() - 0.5) * directionX;
    }

    boolean missedCut(Sensors sensors, HunterWatchAirFlight flight) {
        return !sensors.gliding() || passed(sensors) || flight.stopped();
    }

    boolean passed(Sensors sensors) {
        BlockPos point = target.get();
        return destination != null && (sensors.x() - point.getX() - 0.5) * directionX
            + (sensors.z() - point.getZ() - 0.5) * directionZ > 0;
    }

    private static double horizontalDistance(Sensors sensors, BlockPos point) {
        return Math.hypot(point.getX() + 0.5 - sensors.x(), point.getZ() + 0.5 - sensors.z());
    }

    private void fixDirection(Sensors sensors, BlockPos point, double distance) {
        double speed = Math.hypot(sensors.velocityX(), sensors.velocityZ());
        directionX = distance > 0 ? (point.getX() + 0.5 - sensors.x()) / distance : speed > 0 ? sensors.velocityX() / speed : 1;
        directionZ = distance > 0 ? (point.getZ() + 0.5 - sensors.z()) / distance : speed > 0 ? sensors.velocityZ() / speed : 0;
        refined = distance <= route.settings.decimal("native-arrival-distance");
        aimed = true;
    }

    private BlockPos carrotBeyond(BlockPos point, Sensors sensors) {
        double lead = Math.max(route.settings.decimal("native-path-distance"), route.settings.decimal("native-min-carrot"));
        double x = point.getX() + 0.5 + directionX * lead;
        double z = point.getZ() + 0.5 + directionZ * lead;
        if (searchTarget && HunterSearchTree.overworldLine(route)) {
            BlockPos goal = BlockPos.ofFloored(x, point.getY(), z);
            return goal.withY(Math.max(point.getY(), HunterSearchTree.overworldLineHeight(route, goal)));
        }
        List<HunterGroundPoint> path = List.of(new HunterGroundPoint(sensors.x(), sensors.z()), new HunterGroundPoint(x, z));
        return BlockPos.ofFloored(x, route.lavaClearance.raise(point.getY(), sensors.feetY(), path), z);
    }

    private boolean movedEnough(BlockPos carrot) {
        return Math.hypot(carrot.getX() - destination.getX(), carrot.getZ() - destination.getZ()) >= RETARGET_BLOCKS
            || Math.abs(carrot.getY() - destination.getY()) >= RETARGET_HEIGHT;
    }
}
