package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.math.BlockPos;

final class HunterCrossingAim {
    static final int ATTEMPTS = 3;
    private final List<BlockPos> tried = new ArrayList<>();
    private BlockPos target;
    private int flightY;
    private double arrivalHeading;
    private int attempt;
    private long lastShiftAt;

    BlockPos target() { return target; }
    int flightY() { return flightY; }
    double arrivalHeading() { return arrivalHeading; }
    List<BlockPos> tried() { return List.copyOf(tried); }
    int attemptNumber() { return attempt + 1; }
    boolean chosen() { return target != null; }
    boolean untried() { return tried.isEmpty(); }
    boolean first() { return attempt == 0; }
    boolean attemptsLeft() { return attempt + 1 < ATTEMPTS; }
    boolean lastAttemptUsed() { return attempt + 1 >= ATTEMPTS; }

    void beginFlight(int altitude, double heading) {
        flightY = altitude;
        arrivalHeading = heading;
    }

    void aimAt(BlockPos point) {
        target = point;
        tried.add(point);
    }

    void aimAtAgain(BlockPos point) {
        target = point;
        if (!tried.contains(point)) tried.add(point);
    }

    void adjustAltitude(BlockPos point) { target = point; }

    boolean shiftReady(long now) { return first() || now - lastShiftAt >= 1_000_000_000L; }

    void shift(long now) {
        lastShiftAt = now;
        attempt++;
        target = null;
    }
}
