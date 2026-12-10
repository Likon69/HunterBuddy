package com.hunterbuddy.behavior.hunter.flight.lava;

import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirEquipment;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterCatchMethod;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterSecondGate;
import com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit;
import java.util.Locale;
import java.util.OptionalDouble;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.util.math.BlockPos;

public final class HunterLavaHazard {
    private final HunterSettings settings;
    private final WorldReader world;
    private final HunterRouteRuntime runtime;
    private final HunterPlayerView player;

    private final HunterLavaClearance lavaClearance;

    private static final long NONE = -1;
    private int lavaSurfaceY;
    private long cellChosenAt = NONE;
    private long sendDelay = NONE;
    private int failedRounds;
    private int ticksInLava;
    private long lowFlightQuietUntil;
    private BlockPos escapeStart;
    private HunterLavaExit escapeMethod;
    private final HunterSecondGate platformGate;


    public boolean fallingTowardLava(Sensors sensors) {
        return !sensors.onGround() && !sensors.gliding() && !sensors.inWater() && !sensors.submerged() && !sensors.inLava()
            && HunterFallCatch.fastFallOverLava(sensors.velocityY(), HunterGroundBelow.lavaGap(world, sensors),
                settings.decimal("lava-fall-min-speed"), settings.integer("lava-fall-min-gap"));
    }

    boolean lavaCushionsFall(Sensors sensors) {
        OptionalDouble gap = HunterGroundBelow.lavaGap(world, sensors);
        var player = world.client().player;
        if (gap.isEmpty() || player == null) return false;
        double damage = HunterFallCatch.landingDamage(player.fallDistance, gap.getAsDouble());
        return HunterFallCatch.cushionWanted(player.hasStatusEffect(StatusEffects.FIRE_RESISTANCE), damage, sensors.health(),
            settings.integer("lava-cushion-health-margin"));
    }

    public boolean outOfLava(Sensors sensors) { return !sensors.inLava(); }

    public boolean standingDry(Sensors sensors) { return sensors.onGround() && !sensors.inLava(); }

    public boolean onEscapePlatform(Sensors sensors) {
        if (escapeMethod != HunterLavaExit.SURFACE || !standingDry(sensors)) return false;
        BlockPos under = HunterLavaTerrain.feet(sensors).down();
        boolean platform = HunterLavaTerrain.obsidianBesideLava(world, under);
        if (platformGate.open()) runtime.log("LAVA_PLATFORM under=" + under.toShortString() + " block=" + world.state(under).getBlock().getTranslationKey() + " platform=" + platform);
        return platform;
    }

    boolean glideAvailable(Sensors sensors) { return world.elytraEquipped() || HunterAirEquipment.ELYTRA.owned(world); }

    boolean roomToGlide(Sensors sensors) {
        OptionalDouble gap = HunterGroundBelow.lavaGap(world, sensors);
        return gap.isPresent() && gap.getAsDouble() > settings.integer("lava-glide-min-height");
    }

    public boolean escapeWanted(Sensors sensors) {
        return sensors.inLava() && !sensors.gliding() && ticksInLava >= settings.integer("lava-sink-escape-ticks");
    }

    void noteFall(Sensors sensors) {
        OptionalDouble gap = HunterGroundBelow.lavaGap(world, sensors);
        if (gap.isPresent()) lavaSurfaceY = (int) Math.round(sensors.y() - gap.getAsDouble());
        cellChosenAt = NONE;
        sendDelay = NONE;
    }

    public void noteCellChosen(long tick) { if (cellChosenAt == NONE) cellChosenAt = tick; }

    public void noteSent(long tick) { if (cellChosenAt != NONE) sendDelay = tick - cellChosenAt; }

    void noteCaught(HunterCatchMethod method, Sensors sensors) {
        runtime.log(String.format(Locale.ROOT, "LAVA_FALL_CAUGHT method=%s y=%d lavaY=%d sendDelay=%d", method, sensors.feetY(), lavaSurfaceY, sendDelay));
    }

    void noteEscapeStart(Sensors sensors) {
        escapeStart = new BlockPos(sensors.feetX(), sensors.feetY(), sensors.feetZ());
        escapeMethod = null;
    }

    void noteEscapeMethod(HunterLavaExit method) { escapeMethod = method; }

    void noteEscaped(Sensors sensors) {
        failedRounds = 0;
        runtime.log(escapeLine(new BlockPos(sensors.feetX(), sensors.feetY(), sensors.feetZ()).toShortString()));
    }

    void noteEscapeFailed() {
        failedRounds++;
        runtime.log(escapeLine("none"));
    }

    void observe(long tick, Sensors sensors) {
        ticksInLava = sensors.inLava() ? ticksInLava + 1 : 0;
        if (!sensors.inLava()) failedRounds = 0;
        if (sensors.gliding() && ticksInLava == settings.integer("lava-glide-escape-ticks")) runtime.log("LAVA_ESCAPE_WHILE_GLIDING ticks=" + ticksInLava);
        if (!sensors.gliding() || tick < lowFlightQuietUntil) return;
        OptionalDouble gap = HunterGroundBelow.lavaGap(world, sensors);
        if (gap.isEmpty() || gap.getAsDouble() >= settings.integer("lava-low-flight-blocks")) return;
        lowFlightQuietUntil = tick + HunterTreeKit.ticks(settings.integer("lava-low-flight-log-seconds"));
        runtime.log(String.format(Locale.ROOT, "LAVA_LOW_FLIGHT y=%d gap=%.1f", sensors.feetY(), gap.getAsDouble()));
    }

    private String escapeLine(String out) {
        return String.format(Locale.ROOT, "LAVA_ESCAPE start=%s method=%s out=%s failed=%d",
            escapeStart == null ? "none" : escapeStart.toShortString(), escapeMethod == null ? "none" : escapeMethod, out, failedRounds);
    }

    public boolean flyingUnderCeiling() { return player.underCeiling(); }

    public HunterGroundBelow.Floor floorBelow(BlockPos feet) { return player.floorBelow(feet); }

    public HunterLavaClearance lavaClearance() { return lavaClearance; }


    public HunterLavaHazard(HunterSettings settings, WorldReader world, HunterRouteRuntime runtime, HunterPlayerView player) {
        this.settings = settings;
        this.world = world;
        this.runtime = runtime;
        this.player = player;
        platformGate = new HunterSecondGate(() -> world.client().world == null ? 0 : world.client().world.getTime());
        lavaClearance = new HunterLavaClearance(player::floorBelow, player::underCeiling, () -> settings.integer("nether-lava-clearance"));
    }

}
