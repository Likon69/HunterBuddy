package com.hunterbuddy.behavior.hunter.route.composition;

public final class HunterBudget {
    private static final double MAX_STEP_BLOCKS = 100;
    private static final double BLOCKS_PER_KM = 1000;
    private static final double MILLIS_PER_HOUR = 3_600_000;
    private double lastX;
    private double lastZ;
    private double blocks;
    private long startedAt = -1;

    public void spend(double x, double z, long now) {
        double step = started() ? Math.hypot(x - lastX, z - lastZ) : 0;
        if (!started()) startedAt = now;
        if (step <= MAX_STEP_BLOCKS) blocks += step;
        lastX = x;
        lastZ = z;
    }

    public boolean exhausted(int maxKilometres, int maxHours, long now) {
        return blocks >= maxKilometres * BLOCKS_PER_KM || hours(now) >= maxHours;
    }

    public long kilometres() {
        return (long) (blocks / BLOCKS_PER_KM);
    }

    public long hours(long now) {
        return started() ? (long) ((now - startedAt) / MILLIS_PER_HOUR) : 0;
    }

    private boolean started() {
        return startedAt >= 0;
    }
}
