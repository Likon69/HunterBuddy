package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.Scope;
import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.mc.FlightPlan;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

public final class HunterNativeCourse {
    public static final Key<String> FAILURE = new Key<>("hunter-native-failure", String.class, Scope.OWNER, false);
    public static final Key<BlockPos> DESTINATION = new Key<>("hunter-native-destination", BlockPos.class, Scope.OWNER, false);
    final FlightPlan plan;
    final HunterSettings settings;
    final Supplier<BlockPos> destination;
    final Consumer<String> log;
    final HunterFlightDistance flightDistance;
    final HunterRetargetRule retargets;
    boolean prepared;
    boolean launched;
    boolean arrived;
    FailureCode failureCode;
    String failureReason;
    BlockPos commanded;
    double commandedHeading;
    String pendingReason;
    int pendingTicks;

    public HunterNativeCourse(FlightPlan plan, HunterSettings settings, Supplier<BlockPos> destination,
                              Consumer<String> log, HunterFlightDistance flightDistance) {
        this.plan = plan;
        this.settings = settings;
        this.destination = destination;
        this.log = log;
        this.flightDistance = flightDistance;
        retargets = new HunterRetargetRule(settings);
    }

    boolean finished() { return arrived || failed(); }
    boolean failed() { return failureCode != null; }
    boolean settingsInvalid() { return settings.decimal("native-advance-distance") >= settings.decimal("native-path-distance"); }
    boolean landingDue(Sensors sensors) {
        return !plan.cruiseThrough && sensors.gliding() && plan.distance(plan.destination) <= settings.decimal("native-arrival-distance");
    }
    boolean arrivedOnFoot(Sensors sensors) {
        return !plan.cruiseThrough && sensors.onGround() && !sensors.gliding() && plan.distance(plan.destination) <= 12;
    }
    boolean landedAway(Sensors sensors) {
        return !plan.cruiseThrough && sensors.onGround() && !sensors.gliding() && launched && plan.distance(plan.destination) > 12;
    }
    boolean flightReserveReached() { return !plan.outputs.flight().rocketAvailable() || plan.totalDurability() <= plan.returnWear() + 16; }
    boolean needsPreparation() { return !prepared || plan.maintenanceNeeded(); }
    boolean flightPrepared() { return prepared; }

    double distanceToCommanded(Sensors sensors) {
        return Math.hypot(commanded.getX() - sensors.x(), commanded.getZ() - sensors.z());
    }

    double deviationFromCommanded(BlockPos desired) {
        return Math.hypot(desired.getX() - commanded.getX(), desired.getZ() - commanded.getZ());
    }

    double turnTo(double heading) {
        return Math.abs(Math.toDegrees(Math.atan2(Math.sin(heading - commandedHeading), Math.cos(heading - commandedHeading))));
    }
}
