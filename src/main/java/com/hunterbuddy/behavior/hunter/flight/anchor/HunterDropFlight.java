package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import java.util.Locale;
import net.minecraft.util.math.BlockPos;

public final class HunterDropFlight {
    public static final int NEED = 0;
    private static final int EXPECTED_DURATION_FACTOR = 2;
    private static final long MILLIS_PER_TICK = 50;
    private static final int MIN_PLANNED_TICKS = 8;
    private static final double MIN_BODY_FALL = 2;
    private HunterDropPhysics.Motion cut;
    private HunterDropPhysics.Prediction prediction;
    private String dimension;
    private BlockPos anchor;
    private long cutAtMs;
    private int rescuedAttempt = -1;
    private int rescued;
    private long rescuedCutAt = -1;
    private long lastRescueAtMs = -1;

    void begin(Sensors sensors) {
        cut = HunterDropPhysics.Motion.of(sensors);
        cutAtMs = System.currentTimeMillis();
        prediction = HunterDropPhysics.predict(sensors);
        dimension = sensors.dimensionKey();
    }

    public void log(HunterRoute route, String event, String id, BlockPos actual) {
        if (cut == null) return;
        route.runtime().log(String.format(Locale.ROOT,
            "%s %s speed=%.6f vy=%.6f predictedCell=%s predictedFall=%.6f predictedBodyFall=%.6f predictedTicks=%d actualCell=%s actualFall=%.6f",
            event, id, Math.hypot(cut.vx(), cut.vz()), cut.vy(), prediction.cell().toShortString(), prediction.fall(), prediction.bodyFall(),
            prediction.ticks(), actual.toShortString(), cut.y() - actual.getY()));
    }

    public String caughtFigures(Sensors sensors) {
        if (cut == null || prediction == null) return "cut=none";
        BlockPos cell = prediction.cell();
        return String.format(Locale.ROOT, "cutY=%.1f predictedFall=%.1f bodyFall=%.1f caughtY=%.1f msSinceCut=%d horizontalGap=%.1f",
            cut.y(), prediction.fall(), prediction.bodyFall(), sensors.y(), System.currentTimeMillis() - cutAtMs, Math.hypot(cell.getX() + 0.5 - sensors.x(), cell.getZ() + 0.5 - sensors.z()));
    }

    public boolean plannedFallInProgress(Sensors sensors) { return plannedFallInProgress(sensors, -1); }

    public boolean plannedFallInProgress(Sensors sensors, int attempt) {
        double body = rescues(attempt) > 0 ? Math.max(prediction == null ? 0 : prediction.bodyFall(), MIN_BODY_FALL) : prediction == null ? 0 : prediction.bodyFall();
        return cut != null && prediction != null && sensors.dimensionKey().equals(dimension) && sensors.y() > cut.y() - body;
    }

    public long msSinceCut(long nowMs) { return cut == null ? -1 : nowMs - cutAtMs; }

    public boolean withinExpectedDuration(long nowMs) { return withinExpectedDuration(nowMs, -1); }

    public boolean withinExpectedDuration(long nowMs, int attempt) {
        int ticks = prediction == null ? 0 : rescues(attempt) > 0 ? Math.max(prediction.ticks(), MIN_PLANNED_TICKS) : prediction.ticks();
        return cut != null && prediction != null && nowMs - cutAtMs <= EXPECTED_DURATION_FACTOR * ticks * MILLIS_PER_TICK;
    }

    public void noteRescued(int attempt) {
        lastRescueAtMs = System.currentTimeMillis();
        if (attempt != rescuedAttempt) {
            rescuedAttempt = attempt;
            rescued = 0;
            rescuedCutAt = -1;
        }
        if (cutAtMs == rescuedCutAt) return;
        rescuedCutAt = cutAtMs;
        rescued++;
    }

    public boolean cutAfterLastRescue() { return cut != null && cutAtMs > lastRescueAtMs; }

    public boolean awaitingAnchor(Sensors sensors, long nowMs) {
        return cutAfterLastRescue() && anchor == null && sensors.dimensionKey().equals(dimension)
            && nowMs - cutAtMs <= HunterDropPhysics.ANCHOR_WAIT_TICKS * MILLIS_PER_TICK;
    }

    public java.util.OptionalDouble fallenSinceCut(Sensors sensors) {
        if (!cutAfterLastRescue()) return java.util.OptionalDouble.empty();
        double fallen = cut.y() - sensors.y();
        return fallen >= 0 ? java.util.OptionalDouble.of(fallen) : java.util.OptionalDouble.empty();
    }

    public void forgetRescues() {
        rescuedAttempt = -1;
        rescued = 0;
        rescuedCutAt = -1;
    }

    public int rescues(int attempt) { return attempt >= 0 && attempt == rescuedAttempt ? rescued : 0; }

    public void clear() { cut = null; prediction = null; dimension = null; anchor = null; }

    public BlockPos anchor() { return anchor; }

    public boolean standsOnAnchor(Sensors sensors) { return HunterAnchorSupport.onCell(sensors, anchor); }
    public HunterDropPhysics.Motion cut() { return cut; }
    String dimension() { return dimension; }

    public void noteAnchor(BlockPos point) { anchor = point; }
}
