package com.hunterbuddy.behavior.hunter.crossing.passage;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.util.math.BlockPos;

public final class HunterAscentShaft {
    private final Set<Long> columns = new HashSet<>();
    private boolean climbing;
    private boolean reopenFailed;

    public void note(BlockPos cell) { columns.add(column(cell)); }

    public boolean contains(BlockPos cell) { return columns.contains(column(cell)); }

    public void clear() {
        columns.clear();
        climbing = false;
        reopenFailed = false;
    }

    public boolean climbing() { return climbing; }

    public boolean glideRecoverable(boolean gliding, boolean inWater, boolean submerged) {
        return climbing && !reopenFailed && HunterAscentClimb.reopenDue(gliding, inWater, submerged);
    }

    void noteReopenEnd(boolean failed) { reopenFailed = failed; }

    void beginClimb() {
        climbing = true;
        reopenFailed = false;
    }

    void endClimb() {
        climbing = false;
        reopenFailed = false;
    }

    private static long column(BlockPos cell) { return new BlockPos(cell.getX(), 0, cell.getZ()).asLong(); }
}
