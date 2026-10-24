package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Sensors;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

final class HunterAirApproach {
    static final int AIR_DISTANCE = 16;
    private static final int RETARGET_BLOCKS = 8;
    private static final int RETARGET_HEIGHT = 2;
    private final HunterRoute route;
    private final Supplier<BlockPos> target;
    private double directionX;
    private double directionZ;
    private boolean aimed;
    private boolean refined;
    private BlockPos destination;

    HunterAirApproach(HunterRoute route, Supplier<BlockPos> target) {
        this.route = route;
        this.target = target;
    }

    void reset() { aimed = false; refined = false; destination = null; }

    void aim(Sensors sensors) {
        BlockPos point = target.get();
        double dx = point.getX() + 0.5 - sensors.x();
        double dz = point.getZ() + 0.5 - sensors.z();
        double distance = Math.hypot(dx, dz);
        double arrival = route.settings.decimal("native-arrival-distance");
        if (!aimed || !refined && distance <= arrival) {
            double speed = Math.hypot(sensors.velocityX(), sensors.velocityZ());
            directionX = distance > 0 ? dx / distance : speed > 0 ? sensors.velocityX() / speed : 1;
            directionZ = distance > 0 ? dz / distance : speed > 0 ? sensors.velocityZ() / speed : 0;
            refined = distance <= arrival;
            aimed = true;
        }
        double lead = route.settings.decimal("native-path-distance");
        BlockPos carrot = BlockPos.ofFloored(point.getX() + 0.5 + directionX * lead, point.getY(), point.getZ() + 0.5 + directionZ * lead);
        if (destination == null || Math.hypot(carrot.getX() - destination.getX(), carrot.getZ() - destination.getZ()) >= RETARGET_BLOCKS
            || Math.abs(carrot.getY() - destination.getY()) >= RETARGET_HEIGHT) destination = carrot;
    }

    BlockPos destination() { return Objects.requireNonNull(destination, "air approach is not aimed"); }

    boolean missedCut(Sensors sensors, HunterWatchAirFlight flight) {
        return !sensors.gliding() || passed(sensors) || flight.stopped();
    }

    boolean passed(Sensors sensors) {
        BlockPos point = target.get();
        return destination != null && (sensors.x() - point.getX() - 0.5) * directionX
            + (sensors.z() - point.getZ() - 0.5) * directionZ > 0;
    }
}
