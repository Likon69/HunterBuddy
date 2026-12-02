package com.hunterbuddy.behavior.hunter.flight.takeoff;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.mc.flight.FlightTerrain;
import net.minecraft.util.math.Vec3d;
import com.hunterbuddy.behavior.mc.runtime.Conditions;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;

public final class HunterTakeoffOwner {
    static final int MAX_ATTEMPTS = 2;
    private static final float SECTOR_DEGREES = 11.25f;
    private final FlightPlan plan;
    private final Consumer<String> log;
    private final Predicate<BlockPos> ownShaft;
    private final Predicate<Sensors> ownPlatform;
    private final Function<Sensors, String> handoffFacts;
    private final Predicate<BlockPos> inPortal;
    private HunterTakeoffMode mode = HunterTakeoffMode.BARITONE;
    private int attempts;
    private boolean handoffLogged;
    private String aim = "";

    public HunterTakeoffOwner(FlightPlan plan, Consumer<String> log, Predicate<BlockPos> ownShaft, Predicate<Sensors> ownPlatform, Function<Sensors, String> handoffFacts, Predicate<BlockPos> inPortal) {
        this.plan = plan;
        this.handoffFacts = handoffFacts;
        this.inPortal = inPortal;
        this.log = log;
        this.ownShaft = ownShaft;
        this.ownPlatform = ownPlatform;
    }

    public boolean due(Sensors sensors) {
        if (sensors.gliding()) {
            attempts = 0;
            handoffLogged = false;
            return false;
        }
        mode = HunterChooseTakeoff.choose(attempts, sensors, plan, ownShaft, ownPlatform, inPortal);
        if (mode == HunterTakeoffMode.IN_PLACE) aim = aim(sensors);
        if (mode == HunterTakeoffMode.BARITONE && !handoffLogged) {
            handoffLogged = true;
            log.accept("TAKEOFF_MODE mode=baritone result=handoff" + handoffFacts.apply(sensors) + " ownShaft=" + HunterVoidAhead.inOwnShaft(plan.world(), plan.world().feet(), ownShaft)
                + " ownPlatform=" + ownPlatform.test(sensors));
        }
        return mode != HunterTakeoffMode.BARITONE;
    }

    HunterTakeoffMode mode() { return mode; }

    void noteEnded(boolean gliding, String reason) {
        attempts++;
        log.accept("TAKEOFF_MODE mode=" + mode.label() + " result=" + (gliding ? "gliding" : "failed " + reason)
            + (mode == HunterTakeoffMode.IN_PLACE ? aim : ""));
    }

    private String aim(Sensors sensors) {
        Vec3d feet = new Vec3d(sensors.x(), sensors.y(), sensors.z());
        BlockPos destination = plan.course().destination();
        float desired = FlightTerrain.desiredYaw(feet, destination, sensors.yaw());
        Float launch = FlightTerrain.launchYaw(feet, plan.world(), destination, sensors.yaw()).orElse(null);
        boolean free = launch != null && Math.abs(Conditions.wrap(launch - desired)) <= SECTOR_DEGREES;
        return " launchYaw=" + (launch == null ? "none" : String.format(Locale.ROOT, "%.1f", launch))
            + " desiredYaw=" + String.format(Locale.ROOT, "%.1f", desired)
            + " destination=" + (destination == null ? "none" : destination.getX() + "," + destination.getY() + "," + destination.getZ())
            + " sector=" + (free ? "free" : "blocked");
    }
}
