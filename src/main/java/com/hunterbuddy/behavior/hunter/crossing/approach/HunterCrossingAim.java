package com.hunterbuddy.behavior.hunter.crossing.approach;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.math.BlockPos;

public final class HunterCrossingAim {
    private java.util.function.IntSupplier crossingTicks = () -> 0;
    private java.util.function.IntSupplier approachTicks = () -> 0;
    private String diag = "";
    private BlockPos unloadedPoint;
    private boolean budgetAbort;
    private boolean transientAbort;

    static final int ATTEMPTS = 3;
    private final List<BlockPos> tried = new ArrayList<>();
    private static final int MAX_CLIMB_RETRIES = 2;
    private BlockPos climbFor;
    private int climbRetries;
    private final List<BlockPos> earlier = new ArrayList<>();
    private BlockPos target;
    private int flightY;
    private double arrivalHeading;
    private int attempt;
    private long lastShiftAt;
    private boolean unloadedChoice;
    private boolean airPassFailed;
    private boolean cutCaughtByLava;
    private boolean takeoffFailed;
    private int shifts;
    private int failedTakeoffs;

    public BlockPos target() { return target; }
    int flightY() { return flightY; }
    double arrivalHeading() { return arrivalHeading; }
    public List<BlockPos> tried() {
        List<BlockPos> all = new ArrayList<>(earlier);
        for (BlockPos point : tried) if (!all.contains(point)) all.add(point);
        return List.copyOf(all);
    }

    public void excludeEarlier(List<BlockPos> sites) { earlier.addAll(sites); }
    public int attemptNumber() { return attempt + 1; }

    public int shiftNumber() { return shifts; }
    public boolean chosen() { return target != null; }
    boolean untried() { return tried.isEmpty(); }
    public void noteAirPassFailed() { airPassFailed = true; }

    public int takeClimbRetry() {
        if (target == null) return 0;
        if (!target.equals(climbFor)) {
            climbFor = target;
            climbRetries = 0;
        }
        return climbRetries >= MAX_CLIMB_RETRIES ? 0 : ++climbRetries;
    }
    public boolean airPassFailed() { return airPassFailed; }
    public void noteCutCaughtByLava() { cutCaughtByLava = true; }
    public boolean cutCaughtByLava() { return cutCaughtByLava; }
    public boolean first() { return attempt == 0; }
    public boolean attemptsLeft() { return attempt + 1 < ATTEMPTS; }
    public boolean lastAttemptUsed() { return attempt + 1 >= ATTEMPTS; }

    void beginFlight(int altitude, double heading) {
        flightY = altitude;
        arrivalHeading = heading;
    }

    void aimAt(BlockPos point) {
        target = point;
        tried.add(point);
    }

    public void aimAtAgain(BlockPos point) {
        target = point;
        if (!tried.contains(point)) tried.add(point);
    }

    public void adjustAltitude(BlockPos point) { target = point; }

    void noteChoiceUnloaded(boolean unloaded) { unloadedChoice = unloaded; }

    boolean takeUnloadedChoice() {
        boolean was = unloadedChoice;
        unloadedChoice = false;
        return was;
    }

    public boolean shiftReady(long now) { return first() || now - lastShiftAt >= 1_000_000_000L; }

    public void shift(long now) {
        lastShiftAt = now;
        shifts++;
        if (takeoffFailed) {
            takeoffFailed = false;
            if (++failedTakeoffs <= ATTEMPTS) return;
        }
        failedTakeoffs = 0;
        attempt++;
        target = null;
        cutCaughtByLava = false;
    }

    public void noteTakeoffFailed() { takeoffFailed = true; }

    public void trackCrossingTicks(java.util.function.IntSupplier source) { crossingTicks = source; }
    void trackApproachTicks(java.util.function.IntSupplier source) { approachTicks = source; }
    void noteDiagnostic(String line) { diag = line; }
    void noteUnloadedPoint(BlockPos point) { unloadedPoint = point; }
    public void noteFailure(com.hunterbuddy.behavior.core.result.Failure typed) {
        budgetAbort = typed != null && typed.code() == com.hunterbuddy.behavior.core.result.FailureCode.BUDGET;
        transientAbort = budgetAbort || unloadedPoint != null;
    }

    public String takeDiag(String fallback) {
        String line = diag.isEmpty() ? "reason=" + fallback + " target=unknown" : diag;
        diag = "";
        return line;
    }
    public java.util.function.IntSupplier crossingTicks() { return crossingTicks; }

    public java.util.function.IntSupplier approachTicks() { return approachTicks; }

    public BlockPos unloadedPoint() { return unloadedPoint; }

    public boolean budgetAbort() { return budgetAbort; }

    public boolean transientAbort() { return transientAbort; }

    public void deferForSupplies() { transientAbort = true; }
}
