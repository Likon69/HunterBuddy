package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropFlight;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.hunter.flight.lava.HunterFallCatch;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterRescuedCut;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterAirborneDanger;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterRedeployReserve;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterRecoveryLanding;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import java.util.List;
import java.util.OptionalDouble;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;

public final class HunterFallRescue {
    static final String NAME = "falling-without-glide";
    static final String LABEL = "FALL_RESCUE";
    static final String CROSSING_DROP = "crossing-drop";
    static final String REGEAR_DROP = "regear-drop";
    static final String ROCKET_ASCENT = "rocket-ascent";
    static final String TAKEOFF = "takeoff";
    static final String PORTAL_WAIT = "portal-wait";
    static final String STEADY_DROP = "steady-anchor-drop";
    static final String ANCHOR_AWAITED = "anchor-awaited";
    static final String ARRIVAL_UNLOADED = "arrival-not-loaded";
    static final List<String> EXEMPTIONS = List.of(ANCHOR_AWAITED, CROSSING_DROP, REGEAR_DROP, STEADY_DROP, ROCKET_ASCENT, TAKEOFF, PORTAL_WAIT, ARRIVAL_UNLOADED);
    private final HunterRoute route;
    private final Function<Sensors, OptionalDouble> ground;
    private final LongSupplier clock;
    private final Predicate<Sensors> lavaFall;
    private final Predicate<Sensors> floorSafe;
    private final HunterFallRescueJournal journal;
    private static final String NOT_LOADED = "not-loaded";
    private Supplier<String> unknownReason = this::groundReason;
    private boolean active;
    private long takenAt;

    HunterFallRescue(HunterRoute route, Function<Sensors, OptionalDouble> ground, Predicate<Sensors> lavaFall, LongSupplier clock, Supplier<String> stage) {
        this(route, ground, lavaFall, clock, stage, sensors -> HunterGroundBelow.safeDuringFall(route.world(), sensors, route.settings().integer("lava-anchor-margin")));
    }

    HunterFallRescue(HunterRoute route, Function<Sensors, OptionalDouble> ground, Predicate<Sensors> lavaFall, LongSupplier clock, Supplier<String> stage,
                     Predicate<Sensors> floorSafe) {
        this.floorSafe = floorSafe;
        this.route = route;
        this.ground = ground;
        this.lavaFall = lavaFall;
        this.clock = clock;
        this.journal = new HunterFallRescueJournal(route.runtime()::log, stage, this::footing, this::groundReason);
    }

    static Node guard(HunterRoute route) {
        return guard(route, sensors -> HunterAirborneDanger.groundDistance(route.world(), sensors), route.lava()::fallingTowardLava, System::currentTimeMillis, () -> activity());
    }

    static Node guard(HunterRoute route, Function<Sensors, OptionalDouble> ground, Predicate<Sensors> lavaFall, LongSupplier clock, Supplier<String> stage) {
        return guard(route, ground, lavaFall, clock, stage, sensors -> HunterGroundBelow.safeDuringFall(route.world(), sensors, route.settings().integer("lava-anchor-margin")));
    }

    static Node guard(HunterRoute route, Function<Sensors, OptionalDouble> ground, Predicate<Sensors> lavaFall, LongSupplier clock, Supplier<String> stage,
                      Predicate<Sensors> floorSafe) {
        HunterFallRescue rescue = new HunterFallRescue(route, ground, lavaFall, clock, stage, floorSafe);
        return new Guard(new Condition(NAME, rescue::due), HunterTreeKit.fallback(LABEL, HunterRecoveryLanding.restoreGlideOrCatch(route), new HunterNoteRouteFailure(route, LABEL)));
    }

    boolean due(Sensors sensors) {
        OptionalDouble distance = ground.apply(sensors);
        boolean falling = HunterAirborneDanger.fallingWithoutGlide(sensors, distance) && !lavaFall.test(sensors);
        String exemption = falling ? voluntary(sensors, distance) : null;
        boolean due = falling && exemption == null;
        journal.exemption(exemption, sensors);
        if (due && !active) take(sensors, distance);
        else if (!due && active) release(sensors, distance);
        journal.remember(exemption);
        return due;
    }

    private static String activity() {
        try {
            return java.util.Objects.toString(HunterActivity.current().action(), "unknown");
        } catch (RuntimeException ex) {
            return "unknown";
        }
    }

    private String ended(String exemption, Sensors sensors) {
        long now = clock.getAsLong();
        return switch (exemption) {
            case CROSSING_DROP -> route.crossingRun().skip() == null ? "owner-gone" : !route.crossingRun().skip().drop().withinExpectedDuration(now, route.crossingRun().skip().aim().attemptNumber()) ? "duration" : "depth";
            case REGEAR_DROP -> !route.regear().started() || route.regear().done() || route.runState().endReached() ? "owner-gone"
                : !route.regear().drop().withinExpectedDuration(now, HunterDropFlight.NEED) ? "duration" : "depth";
            case STEADY_DROP -> route.flightRecovery().steadyAnchorDrop().cut() == null ? "owner-gone"
                : !route.flightRecovery().steadyAnchorDrop().withinExpectedDuration(now, HunterDropFlight.NEED) ? "duration" : "depth";
            case ROCKET_ASCENT -> !route.crossingRun().ascentShaft().climbing() ? "owner-gone" : "stopped-rising";
            case ARRIVAL_UNLOADED -> "ground-or-speed-changed";
            case ANCHOR_AWAITED -> !awaitingAnAnchor(sensors) ? "owner-gone" : "depth-and-reserve";
            case PORTAL_WAIT -> !route.crossingRun().waitingInThePortal() ? "owner-gone" : sensors.velocityY() < -fallSpeed() ? "fast-fall" : "ground-known";
            default -> route.outputs().flight().running() || sensors.baritoneInControl() ? "fast-fall" : "takeoff-over";
        };
    }

    private long msSinceCut() {
        var skip = route.crossingRun().skip();
        long crossing = skip == null ? -1 : skip.drop().msSinceCut(clock.getAsLong());
        if (crossing >= 0) return crossing;
        long regear = route.regear().drop().msSinceCut(clock.getAsLong());
        return regear >= 0 ? regear : route.flightRecovery().steadyAnchorDrop().msSinceCut(clock.getAsLong());
    }

    String voluntary(Sensors sensors, OptionalDouble distance) {
        if (anchorAwaited(sensors, distance)) return ANCHOR_AWAITED;
        if (crossingDrop(sensors)) return CROSSING_DROP;
        if (regearDrop(sensors)) return REGEAR_DROP;
        if (steadyDrop(sensors)) return STEADY_DROP;
        if (rocketAscent(route.crossingRun().ascentShaft().climbing(), sensors.velocityY(), recoverableOverASurvivableFloor(sensors, distance))) return ROCKET_ASCENT;
        if (takeoff(sensors)) return TAKEOFF;
        if (arrivalUnloaded(sensors, distance)) return ARRIVAL_UNLOADED;
        return portalWait(sensors, distance) ? PORTAL_WAIT : null;
    }

    static boolean rocketAscent(boolean climbing, double verticalSpeed, boolean recoverableWithGroundToSpare) { return climbing && (verticalSpeed > 0 || recoverableWithGroundToSpare); }

    static boolean survivableLanding(boolean floorSafe, double fallDistance, double groundDistance, double health, int healthMargin) {
        return floorSafe && HunterFallCatch.landingDamage(fallDistance, groundDistance) < health - healthMargin;
    }

    private boolean recoverableOverASurvivableFloor(Sensors sensors, OptionalDouble distance) {
        if (!route.crossingRun().ascentShaft().glideRecoverable(sensors.gliding(), sensors.inWater(), sensors.submerged()) || distance.isEmpty()) return false;
        var player = route.world().client().player;
        return survivableLanding(floorSafe.test(sensors), player == null ? 0 : player.fallDistance, distance.getAsDouble(), sensors.health(),
            route.settings().integer("lava-cushion-health-margin"));
    }

    private boolean anchorAwaited(Sensors sensors, OptionalDouble distance) {
        if (!awaitingAnAnchor(sensors) || distance.isEmpty()) return false;
        OptionalDouble fallen = route.crossingRun().awaitingItsAnchor() ? route.crossingRun().fallenSinceCut(sensors)
            : regearAnchorAwaited(route, sensors, clock.getAsLong()) ? route.regear().drop().fallenSinceCut(sensors) : route.flightRecovery().steadyAnchorDrop().fallenSinceCut(sensors);
        boolean normalDepth = fallen.isPresent() && fallen.getAsDouble() <= HunterRescuedCut.NORMAL_DROP_DEPTH;
        return normalDepth || distance.getAsDouble() > HunterRedeployReserve.blocks(sensors.velocityY());
    }

    static boolean regearAnchorAwaited(HunterRoute route, Sensors sensors, long nowMs) {
        return route.regear().awaitingItsAnchor(sensors, nowMs) && !route.runState().endReached();
    }

    static boolean steadyAnchorAwaited(HunterRoute route, Sensors sensors, long nowMs) {
        return route.flightRecovery().steadyAnchorDrop().awaitingAnchor(sensors, nowMs) && !route.runState().endReached();
    }

    private boolean awaitingAnAnchor(Sensors sensors) {
        return route.crossingRun().awaitingItsAnchor() || regearAnchorAwaited(route, sensors, clock.getAsLong()) || steadyAnchorAwaited(route, sensors, clock.getAsLong());
    }

    private boolean arrivalUnloaded(Sensors sensors, OptionalDouble distance) {
        return distance.isEmpty() && sensors.velocityY() >= 0 && NOT_LOADED.equals(unknownReason.get());
    }

    private boolean portalWait(Sensors sensors, OptionalDouble distance) {
        return distance.isEmpty() && sensors.velocityY() >= -fallSpeed() && route.crossingRun().waitingInThePortal();
    }

    private double fallSpeed() { return route.settings().decimal("lava-fall-min-speed"); }

    private String footing(Sensors sensors) {
        try {
            BlockPos feet = route.world().feet();
            return "onGround=" + sensors.onGround() + " feetBlock=" + name(feet) + " belowBlock=" + name(feet.below());
        } catch (RuntimeException ex) {
            return "onGround=" + sensors.onGround() + " feetBlock=unknown belowBlock=unknown";
        }
    }

    private void take(Sensors sensors, OptionalDouble distance) {
        active = true;
        takenAt = clock.getAsLong();
        noteRescued();
        journal.taken(sensors, distance, this::ended, this::msSinceCut);
    }

    private void release(Sensors sensors, OptionalDouble distance) {
        active = false;
        if (sensors.gliding()) route.crossingRun().raiseAfterRescue(sensors, distance);
        journal.released(sensors, distance, clock.getAsLong() - takenAt);
    }

    private void noteRescued() {
        if (route.crossingRun().noteRescued()) return;
        if (route.regear().started() && !route.regear().done()) route.regear().drop().noteRescued(HunterDropFlight.NEED);
        else if (route.flightRecovery().steadyAnchorDrop().cut() != null) route.flightRecovery().steadyAnchorDrop().noteRescued(HunterDropFlight.NEED);
    }

    private String groundReason() {
        try {
            return HunterGroundBelow.unknownReason(route.world(), route.world().feet());
        } catch (RuntimeException ex) {
            return "unreadable";
        }
    }

    private String name(BlockPos pos) { return BuiltInRegistries.BLOCK.getKey(route.world().state(pos).getBlock()).getPath(); }

    private boolean crossingDrop(Sensors sensors) {
        return route.crossingRun().plannedFallInProgress(sensors, clock.getAsLong());
    }

    private boolean regearDrop(Sensors sensors) {
        HunterDropFlight drop = route.regear().drop();
        int attempt = HunterDropFlight.NEED;
        return route.regear().started() && !route.regear().done() && !route.runState().endReached()
            && drop.plannedFallInProgress(sensors, attempt) && drop.withinExpectedDuration(clock.getAsLong(), attempt);
    }

    private boolean steadyDrop(Sensors sensors) {
        HunterDropFlight drop = route.flightRecovery().steadyAnchorDrop();
        return !route.runState().endReached() && drop.plannedFallInProgress(sensors, HunterDropFlight.NEED) && drop.withinExpectedDuration(clock.getAsLong(), HunterDropFlight.NEED);
    }

    private boolean takeoff(Sensors sensors) {
        return (route.outputs().flight().running() || sensors.baritoneInControl()) && sensors.velocityY() >= -route.settings().decimal("lava-fall-min-speed");
    }
}
