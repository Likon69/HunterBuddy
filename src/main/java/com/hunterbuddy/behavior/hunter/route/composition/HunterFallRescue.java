package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropFlight;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterRescuedCut;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterAirborneDanger;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterRedeployReserve;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterRecoveryLanding;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;
import java.util.List;
import java.util.OptionalDouble;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

public final class HunterFallRescue {
    static final String NAME = "falling-without-glide";
    static final String LABEL = "FALL_RESCUE";
    static final String CROSSING_DROP = "crossing-drop";
    static final String REGEAR_DROP = "regear-drop";
    static final String TAKEOFF = "takeoff";
    static final String PORTAL_WAIT = "portal-wait";
    static final String ANCHOR_AWAITED = "anchor-awaited";
    static final String ARRIVAL_UNLOADED = "arrival-not-loaded";
    static final List<String> EXEMPTIONS = List.of(ANCHOR_AWAITED, CROSSING_DROP, REGEAR_DROP, TAKEOFF, PORTAL_WAIT, ARRIVAL_UNLOADED);
    private final HunterRoute route;
    private final Function<Sensors, OptionalDouble> ground;
    private final LongSupplier clock;
    private final Predicate<Sensors> lavaFall;
    private final HunterFallRescueJournal journal;
    private static final String NOT_LOADED = "not-loaded";
    private Supplier<String> unknownReason = this::groundReason;
    private boolean active;
    private long takenAt;

    HunterFallRescue(HunterRoute route, Function<Sensors, OptionalDouble> ground, Predicate<Sensors> lavaFall, LongSupplier clock, Supplier<String> stage) {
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
        HunterFallRescue rescue = new HunterFallRescue(route, ground, lavaFall, clock, stage);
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
            case ARRIVAL_UNLOADED -> "ground-or-speed-changed";
            case ANCHOR_AWAITED -> !awaitingAnAnchor(sensors) ? "owner-gone" : "depth-and-reserve";
            case PORTAL_WAIT -> !route.crossingRun().waitingInThePortal() ? "owner-gone" : sensors.velocityY() < -fallSpeed() ? "fast-fall" : "ground-known";
            default -> route.outputs().flight().running() || sensors.baritoneInControl() ? "fast-fall" : "takeoff-over";
        };
    }

    private long msSinceCut() {
        var skip = route.crossingRun().skip();
        long crossing = skip == null ? -1 : skip.drop().msSinceCut(clock.getAsLong());
        return crossing >= 0 ? crossing : route.regear().drop().msSinceCut(clock.getAsLong());
    }

    String voluntary(Sensors sensors, OptionalDouble distance) {
        if (anchorAwaited(sensors, distance)) return ANCHOR_AWAITED;
        if (crossingDrop(sensors)) return CROSSING_DROP;
        if (regearDrop(sensors)) return REGEAR_DROP;
        if (takeoff(sensors)) return TAKEOFF;
        if (arrivalUnloaded(sensors, distance)) return ARRIVAL_UNLOADED;
        return portalWait(sensors, distance) ? PORTAL_WAIT : null;
    }

    private boolean anchorAwaited(Sensors sensors, OptionalDouble distance) {
        if (!awaitingAnAnchor(sensors) || distance.isEmpty()) return false;
        OptionalDouble fallen = route.crossingRun().awaitingItsAnchor() ? route.crossingRun().fallenSinceCut(sensors) : route.regear().drop().fallenSinceCut(sensors);
        boolean normalDepth = fallen.isPresent() && fallen.getAsDouble() <= HunterRescuedCut.NORMAL_DROP_DEPTH;
        return normalDepth || distance.getAsDouble() > HunterRedeployReserve.blocks(sensors.velocityY());
    }

    static boolean regearAnchorAwaited(HunterRoute route, Sensors sensors, long nowMs) {
        return route.regear().awaitingItsAnchor(sensors, nowMs) && !route.runState().endReached();
    }

    private boolean awaitingAnAnchor(Sensors sensors) {
        return route.crossingRun().awaitingItsAnchor() || regearAnchorAwaited(route, sensors, clock.getAsLong());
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
            return "onGround=" + sensors.onGround() + " feetBlock=" + name(feet) + " belowBlock=" + name(feet.down());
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
    }

    private String groundReason() {
        try {
            return HunterGroundBelow.unknownReason(route.world(), route.world().feet());
        } catch (RuntimeException ex) {
            return "unreadable";
        }
    }

    private String name(BlockPos pos) { return Registries.BLOCK.getId(route.world().state(pos).getBlock()).getPath(); }

    private boolean crossingDrop(Sensors sensors) {
        return route.crossingRun().plannedFallInProgress(sensors, clock.getAsLong());
    }

    private boolean regearDrop(Sensors sensors) {
        HunterDropFlight drop = route.regear().drop();
        int attempt = HunterDropFlight.NEED;
        return route.regear().started() && !route.regear().done() && !route.runState().endReached()
            && drop.plannedFallInProgress(sensors, attempt) && drop.withinExpectedDuration(clock.getAsLong(), attempt);
    }

    private boolean takeoff(Sensors sensors) {
        return (route.outputs().flight().running() || sensors.baritoneInControl()) && sensors.velocityY() >= -route.settings().decimal("lava-fall-min-speed");
    }
}
