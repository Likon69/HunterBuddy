package com.hunterbuddy.behavior.hunter.flight.anchor;

import java.util.OptionalInt;
import net.minecraft.util.math.BlockPos;

public final class HunterClimb {
    public static final int BLOCKED_TICKS = 100;
    public static final int MIN_GAIN = 3;
    public static final int PROGRESS_TICKS = 20;
    static final int LEAD_BLOCKS = 32;
    static final int EXTRA_BLOCKS = 20;
    public enum Event { NONE, BLOCKED }

    private boolean low;
    private boolean blocked;
    private long baselineTick;
    private int baselineY;

    public static boolean tooLow(int feetY, OptionalInt lavaY, int margin, double fall) {
        return lavaY.isPresent() && feetY < HunterGroundBelow.altitudeAboveLava(lavaY.getAsInt(), margin, fall);
    }

    public static BlockPos goal(BlockPos target, double playerX, double playerZ, int safeY, int ceiling) {
        double dx = target.getX() + 0.5 - playerX, dz = target.getZ() + 0.5 - playerZ;
        double length = Math.hypot(dx, dz);
        double lead = Math.min(LEAD_BLOCKS, length);
        double x = length < 1e-6 ? playerX : playerX + dx / length * lead;
        double z = length < 1e-6 ? playerZ : playerZ + dz / length * lead;
        int y = Math.min(ceiling, Math.max(target.getY(), safeY) + EXTRA_BLOCKS);
        return BlockPos.ofFloored(x, y, z);
    }

    public Event step(long tick, int feetY, boolean tooLow) {
        if (!tooLow) {
            low = false;
            blocked = false;
            return Event.NONE;
        }
        if (!low) {
            low = true;
            baselineTick = tick;
            baselineY = feetY;
            return Event.NONE;
        }
        if (blocked) return Event.NONE;
        if (feetY - baselineY >= MIN_GAIN) {
            baselineTick = tick;
            baselineY = feetY;
            return Event.NONE;
        }
        if (tick - baselineTick >= BLOCKED_TICKS) {
            blocked = true;
            return Event.BLOCKED;
        }
        return Event.NONE;
    }

    public void markBlocked() {
        low = true;
        blocked = true;
    }

    public boolean climbing() { return low && !blocked; }

    public boolean blocked() { return blocked; }

    public int gain(int feetY) { return feetY - baselineY; }

    public void reset() {
        low = false;
        blocked = false;
    }
}
