package com.hunterbuddy.modules.tridentfly;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.util.math.Vec3d;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public final class TridentFlightMeasurements {
    private static final int MAX_SAMPLES = 256;
    private final Vec3d origin;
    private Vec3d previous;
    private long previousNanos;
    private int previousTick = -1;
    private boolean previousGliding;
    private boolean discontinuity;
    private double lastSpeed = Double.NaN;
    private double distance;
    private long flightNanos;
    private int excluded;
    private int corrections;
    private long attempt;
    private int releaseTick;
    private long releaseNanos;
    private double baseline;
    private double gain;
    private int following;
    private boolean corrected;
    private boolean releaseObserved;
    private boolean baritoneDriving;
    private final Set<String> confounders = new LinkedHashSet<>();
    private JsonArray samples = new JsonArray();
    private int observed;
    private int noGain;
    private int inconclusive;
    private int lastDrivingTick = -1;
    private long baritoneDrivenTicks;
    private long manualTicks;
    private final Map<String, Integer> refusalTicks = new LinkedHashMap<>();
    private final Map<String, Map<String, Long>> refusals = new LinkedHashMap<>();

    public TridentFlightMeasurements(Vec3d origin) {
        this.origin = origin;
    }

    public JsonArray relative(Vec3d position) {
        JsonArray result = new JsonArray();
        result.add(position.x - origin.x);
        result.add(position.y - origin.y);
        result.add(position.z - origin.z);
        return result;
    }

    public double relativeY(double y) {
        return y - origin.y;
    }

    public void drivingTick(int tick, boolean baritoneDriving) {
        if (tick == lastDrivingTick) return;
        lastDrivingTick = tick;
        if (baritoneDriving) baritoneDrivenTicks++;
        else manualTicks++;
    }

    public boolean hasRefusal(int tick, String phase) {
        return refusalTicks.getOrDefault(phase, -1) == tick;
    }

    public void refusal(int tick, String phase, String reason) {
        if (hasRefusal(tick, phase)) return;
        refusalTicks.put(phase, tick);
        refusals.computeIfAbsent(phase, ignored -> new LinkedHashMap<>()).merge(reason, 1L, Long::sum);
    }

    public void begin(long id, int tick, long nanos, boolean preparationSeen, boolean baritoneDriving) {
        attempt = id;
        releaseTick = tick;
        releaseNanos = nanos;
        baseline = lastSpeed;
        gain = Double.NEGATIVE_INFINITY;
        following = 0;
        corrected = false;
        releaseObserved = false;
        this.baritoneDriving = baritoneDriving;
        confounders.clear();
        if (!preparationSeen) confound("preparation_not_observed");
        samples = new JsonArray();
    }

    public void correction() {
        corrections++;
        discontinuity = true;
        if (attempt != 0) {
            corrected = true;
            confound("server_setback");
        }
    }

    public void confound(String reason) {
        if (attempt != 0) confounders.add(reason);
    }

    public void releaseObserved(long id) {
        if (attempt == id) releaseObserved = true;
    }

    public JsonObject sample(int tick, long nanos, Vec3d position, boolean gliding,
                             boolean horizontalCollision, boolean verticalCollision, float yaw, float pitch) {
        if (tick == previousTick) return null;
        int elapsedTicks = tick - previousTick;
        long elapsedNanos = nanos - previousNanos;
        boolean valid = previous != null && previousGliding && gliding
            && elapsedTicks == 1 && elapsedNanos > 0 && !discontinuity;
        double speed = Double.NaN;
        if (valid) {
            double horizontal = Math.hypot(position.x - previous.x, position.z - previous.z);
            speed = horizontal;
            distance += horizontal;
            flightNanos += elapsedNanos;
        } else if (previous != null) {
            excluded++;
        }
        lastSpeed = speed;
        if (attempt != 0) {
            if (horizontalCollision) confound("horizontal_collision");
            if (verticalCollision) confound("vertical_collision");
            if (!valid) confound("discontinuous_samples");
            JsonArray row = new JsonArray();
            row.add(tick - releaseTick);
            row.add(elapsedNanos);
            if (Double.isFinite(speed)) row.add(speed); else row.add(com.google.gson.JsonNull.INSTANCE);
            row.add(position.y - origin.y);
            if (Float.isFinite(yaw)) row.add(yaw); else row.add(com.google.gson.JsonNull.INSTANCE);
            if (Float.isFinite(pitch)) row.add(pitch); else row.add(com.google.gson.JsonNull.INSTANCE);
            row.add(horizontalCollision);
            row.add(verticalCollision);
            samples.add(row);
            if (tick > releaseTick && valid) {
                following++;
                gain = Math.max(gain, speed - baseline);
            }
        }
        previous = position;
        previousTick = tick;
        previousNanos = nanos;
        previousGliding = gliding;
        discontinuity = false;
        if (attempt != 0 && samples.size() >= MAX_SAMPLES) return finish("sample_limit", nanos);
        return null;
    }

    public JsonObject finish(String reason, long nanos) {
        if (attempt == 0) return null;
        boolean uncertain = following == 0 || !Double.isFinite(baseline) || corrected || !releaseObserved
            || !confounders.isEmpty() || reason.equals("sample_limit");
        String status = uncertain ? "inconclusive"
            : gain > 0 ? "observed_gain_without_setback" : "no_observed_gain";
        if (uncertain) inconclusive++; else if (gain > 0) observed++; else noGain++;
        JsonArray causes = new JsonArray();
        for (String cause : confounders) causes.add(cause);
        JsonObject result = TridentFlightTrace.data("attempt", attempt, "releaseTick", releaseTick,
            "endTick", previousTick, "elapsedNs", nanos - releaseNanos, "reason", reason,
            "status", status, "vBeforeBpt", baseline, "maxFollowingGainBpt", gain,
            "followingSamples", following, "setback", corrected, "confounders", causes, "baritoneDriving", baritoneDriving,
            "releaseSendTailObserved", releaseObserved, "attribution", "gain_observed_causality_not_proven",
            "columns", "tickOffset,dtNs,vHBpt,relativeY,sentYaw,sentPitch,horizontalCollision,verticalCollision", "samples", samples,
            "serverAcknowledgement", false);
        attempt = 0;
        return result;
    }

    public JsonObject summary(long elapsedNanos) {
        return TridentFlightTrace.data("elapsedNs", elapsedNanos, "validFlightNs", flightNanos,
            "distanceH", distance, "meanHKmh", flightNanos > 0 ? distance * 3.6e9 / flightNanos : Double.NaN,
            "excludedIntervals", excluded, "serverCorrections", corrections,
            "observedGains", observed, "noObservedGain", noGain, "inconclusive", inconclusive,
            "baritoneDrivenTicks", baritoneDrivenTicks, "manualTicks", manualTicks,
            "drivingDefinition", "baritone_boost_and_elytra_process_active_at_pre",
            "refusalCounts", refusalSummary(), "refusalCounting", "first_reason_per_phase_per_tick");
    }

    private JsonObject refusalSummary() {
        JsonObject result = new JsonObject();
        result.add("pre", new JsonObject());
        result.add("post", new JsonObject());
        for (var phase : refusals.entrySet()) {
            JsonObject counts = new JsonObject();
            phase.getValue().forEach(counts::addProperty);
            result.add(phase.getKey(), counts);
        }
        return result;
    }
}
