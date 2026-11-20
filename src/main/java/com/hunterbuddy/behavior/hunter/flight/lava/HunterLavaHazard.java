package com.hunterbuddy.behavior.hunter.flight.lava;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirEquipment;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterCatchMethod;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit;
import java.util.Locale;
import java.util.OptionalDouble;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.util.math.BlockPos;

public final class HunterLavaHazard {
    private HunterLavaClearance lavaClearance;

    private static final long NONE = -1;
    private final HunterRoute route;
    private int lavaSurfaceY;
    private long cellChosenAt = NONE;
    private long sendDelay = NONE;
    private int failedRounds;
    private int ticksInLava;
    private long lowFlightQuietUntil;
    private BlockPos escapeStart;
    private HunterLavaExit escapeMethod;

    public HunterLavaHazard(HunterRoute route) { this.route = route; }

    public boolean fallingTowardLava(Sensors sensors) {
        return !sensors.onGround() && !sensors.gliding() && !sensors.inWater() && !sensors.submerged() && !sensors.inLava()
            && HunterFallCatch.fastFallOverLava(sensors.velocityY(), HunterGroundBelow.lavaGap(route.world(), sensors),
                route.settings().decimal("lava-fall-min-speed"), route.settings().integer("lava-fall-min-gap"));
    }

    boolean lavaCushionsFall(Sensors sensors) {
        OptionalDouble gap = HunterGroundBelow.lavaGap(route.world(), sensors);
        var player = route.world().client().player;
        if (gap.isEmpty() || player == null) return false;
        double damage = HunterFallCatch.landingDamage(player.fallDistance, gap.getAsDouble());
        return HunterFallCatch.cushionWanted(player.hasStatusEffect(StatusEffects.FIRE_RESISTANCE), damage, sensors.health(),
            route.settings().integer("lava-cushion-health-margin"));
    }

    public boolean outOfLava(Sensors sensors) { return !sensors.inLava(); }

    boolean standingDry(Sensors sensors) { return sensors.onGround() && !sensors.inLava(); }

    boolean glideAvailable(Sensors sensors) { return route.world().elytraEquipped() || HunterAirEquipment.ELYTRA.owned(route.world()); }

    boolean roomToGlide(Sensors sensors) {
        OptionalDouble gap = HunterGroundBelow.lavaGap(route.world(), sensors);
        return gap.isPresent() && gap.getAsDouble() > route.settings().integer("lava-glide-min-height");
    }

    public boolean escapeWanted(Sensors sensors) {
        return sensors.inLava() && !sensors.gliding();
    }

    void noteFall(Sensors sensors) {
        OptionalDouble gap = HunterGroundBelow.lavaGap(route.world(), sensors);
        if (gap.isPresent()) lavaSurfaceY = (int) Math.round(sensors.y() - gap.getAsDouble());
        cellChosenAt = NONE;
        sendDelay = NONE;
    }

    public void noteCellChosen(long tick) { if (cellChosenAt == NONE) cellChosenAt = tick; }

    public void noteSent(long tick) { if (cellChosenAt != NONE) sendDelay = tick - cellChosenAt; }

    void noteCaught(HunterCatchMethod method, Sensors sensors) {
        route.runtime().log(String.format(Locale.ROOT, "LAVA_FALL_CAUGHT method=%s y=%d lavaY=%d sendDelay=%d", method, sensors.feetY(), lavaSurfaceY, sendDelay));
    }

    void noteEscapeStart(Sensors sensors) {
        escapeStart = new BlockPos(sensors.feetX(), sensors.feetY(), sensors.feetZ());
        escapeMethod = null;
    }

    void noteEscapeMethod(HunterLavaExit method) { escapeMethod = method; }

    void noteEscaped(Sensors sensors) {
        failedRounds = 0;
        route.runtime().log(escapeLine(new BlockPos(sensors.feetX(), sensors.feetY(), sensors.feetZ()).toShortString()));
    }

    void noteEscapeFailed() {
        failedRounds++;
        route.runtime().log(escapeLine("none"));
    }

    void observe(long tick, Sensors sensors) {
        ticksInLava = sensors.inLava() ? ticksInLava + 1 : 0;
        if (!sensors.inLava()) failedRounds = 0;
        if (sensors.gliding() && ticksInLava == route.settings().integer("lava-glide-escape-ticks")) route.runtime().log("LAVA_ESCAPE_WHILE_GLIDING ticks=" + ticksInLava);
        if (!sensors.gliding() || tick < lowFlightQuietUntil) return;
        OptionalDouble gap = HunterGroundBelow.lavaGap(route.world(), sensors);
        if (gap.isEmpty() || gap.getAsDouble() >= route.settings().integer("lava-low-flight-blocks")) return;
        lowFlightQuietUntil = tick + HunterTreeKit.ticks(route.settings().integer("lava-low-flight-log-seconds"));
        route.runtime().log(String.format(Locale.ROOT, "LAVA_LOW_FLIGHT y=%d gap=%.1f", sensors.feetY(), gap.getAsDouble()));
    }

    private String escapeLine(String out) {
        return String.format(Locale.ROOT, "LAVA_ESCAPE start=%s method=%s out=%s failed=%d",
            escapeStart == null ? "none" : escapeStart.toShortString(), escapeMethod == null ? "none" : escapeMethod, out, failedRounds);
    }

    public boolean flyingUnderCeiling() { return route.player().underCeiling(); }

    public HunterGroundBelow.Floor floorBelow(BlockPos feet) { return route.player().floorBelow(feet); }

    public HunterLavaClearance lavaClearance() { return lavaClearance; }

    public void initializeClearance(HunterLavaClearance value) { lavaClearance = value; }
}
