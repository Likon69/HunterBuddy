package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterAirborneDanger;
import java.util.Locale;
import java.util.OptionalDouble;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

final class HunterFallRescueJournal {
    private static final String NONE = "none";
    private final Consumer<String> log;
    private final Supplier<String> stage;
    private final Function<Sensors, String> footing;
    private final Supplier<String> groundReason;
    private String previousExemption;

    HunterFallRescueJournal(Consumer<String> log, Supplier<String> stage, Function<Sensors, String> footing, Supplier<String> groundReason) {
        this.log = log;
        this.stage = stage;
        this.footing = footing;
        this.groundReason = groundReason;
    }

    void exemption(String exemption, Sensors sensors) {
        if (HunterFallRescue.PORTAL_WAIT.equals(exemption) && !exemption.equals(previousExemption)) {
            log.accept(String.format(Locale.ROOT, "FALL_RESCUE_PORTAL_WAIT vy=%.2f %s groundUnknown=%s", sensors.velocityY(), footing.apply(sensors), groundReason.get()));
        }
    }

    void remember(String exemption) { previousExemption = exemption; }

    void taken(Sensors sensors, OptionalDouble ground, BiFunction<String, Sensors, String> ended, LongSupplier cutMs) {
        String ceased = previousExemption == null ? NONE : previousExemption + ":" + ended.apply(previousExemption, sensors);
        long cut = cutMs.getAsLong();
        log.accept(String.format(Locale.ROOT, "FALL_RESCUE_TAKEN vy=%.2f ground=%s gliding=%s ceased=%s msSinceCut=%s stage=%s %s", sensors.velocityY(), text(ground),
            sensors.gliding(), ceased, cut < 0 ? "none" : Long.toString(cut), stage.get(), footing.apply(sensors)));
    }

    void released(Sensors sensors, OptionalDouble ground, long durationMs) {
        String outcome = sensors.gliding() ? "glide-regained" : !HunterAirborneDanger.unsupported(sensors) ? "landed" : "other";
        log.accept(String.format(Locale.ROOT, "FALL_RESCUE_RELEASED durationMs=%d outcome=%s ground=%s vy=%.2f", durationMs, outcome, text(ground), sensors.velocityY()));
    }

    private static String text(OptionalDouble ground) { return ground.isPresent() ? String.format(Locale.ROOT, "%.1f", ground.getAsDouble()) : "unknown"; }
}
