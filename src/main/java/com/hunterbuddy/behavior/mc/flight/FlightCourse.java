package com.hunterbuddy.behavior.mc.flight;

import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

public final class FlightCourse {
    private boolean returning;
    private BlockPos destination;
    private BlockPos home;
    private BlockPos landing;
    private String worldKey;
    private double altitude;
    private double bestDistance = Double.POSITIVE_INFINITY;
    private long improvedAt;
    private boolean cruiseThrough;

    FlightCourse(boolean returning) { this.returning = returning; }

    public boolean returning() { return returning; }
    public BlockPos destination() { return destination; }
    public BlockPos home() { return home; }
    public BlockPos landing() { return landing; }
    public String worldKey() { return worldKey; }
    public double altitude() { return altitude; }
    public double bestDistance() { return bestDistance; }
    public long improvedAt() { return improvedAt; }
    public boolean cruiseThrough() { return cruiseThrough; }

    void initialize(Supplier<BlockPos> destinationSource, Supplier<BlockPos> homeSource, WorldReader world) {
        destination = destinationSource.get().toImmutable();
        home = homeSource.get().toImmutable();
        worldKey = world.storageKey();
    }

    void prepareCruise(TickContext ctx, WorldReader world, int minimumCruiseY) {
        bestDistance = Double.POSITIVE_INFINITY;
        improvedAt = ctx.tick();
        altitude = Math.max(world.feet().getY() + 24, minimumCruiseY);
        if (world.client().world.getDimension().hasCeiling() && world.feet().getY() < 128) {
            altitude = Math.min(112, world.feet().getY() + 16);
        }
        altitude = Math.min(world.topY() - 8, altitude);
    }

    void beginReturn(FlightPlan plan, TickContext ctx) {
        returning = true;
        destination = home;
        bestDistance = plan.distance(home);
        improvedAt = ctx.tick();
        cruiseThrough = false;
    }

    public void followDestination(BlockPos point) { destination = point; }
    public void clearRefusedDestination() { destination = null; }
    public void chooseLanding(BlockPos point) { landing = point; }
    public void clearLanding() { landing = null; }
    public void continueCruising() { cruiseThrough = true; }
    public void approachDestination() { cruiseThrough = false; }

    public void choosePortalLanding(BlockPos point) {
        landing = point;
        destination = point;
    }

    public void retarget(BlockPos point, DoubleSupplier distance, TickContext ctx) {
        destination = point;
        bestDistance = distance.getAsDouble();
        improvedAt = ctx.tick();
    }

    public void steerTo(BlockPos point, DoubleSupplier distance, TickContext ctx) {
        destination = point;
        landing = null;
        bestDistance = distance.getAsDouble();
        improvedAt = ctx.tick();
    }

    public void noteProgress(double distance, TickContext ctx) {
        bestDistance = distance;
        improvedAt = ctx.tick();
    }

    public void beginDistanceMeasurement(double distance) { bestDistance = distance; }

    public void restartProgress(TickContext ctx) {
        improvedAt = ctx.tick();
        bestDistance = Double.POSITIVE_INFINITY;
    }

    public void resumeAfter(long ticks) { improvedAt += ticks; }
}
