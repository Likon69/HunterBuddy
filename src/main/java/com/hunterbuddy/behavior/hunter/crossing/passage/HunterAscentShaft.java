package com.hunterbuddy.behavior.hunter.crossing.passage;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.util.math.BlockPos;

public final class HunterAscentShaft {
    private final Set<Long> columns = new HashSet<>();
    private boolean climbing;
    private boolean interrupted;
    private BlockPos climbColumn;
    private int resumes;

    public void note(BlockPos cell) { columns.add(column(cell)); }

    public boolean contains(BlockPos cell) { return columns.contains(column(cell)); }

    public void clear() {
        columns.clear();
        climbing = false;
        interrupted = false;
        climbColumn = null;
        resumes = 0;
    }

    public boolean climbing() { return climbing; }

    public boolean interrupted() { return interrupted; }

    public BlockPos climbColumn() { return climbColumn; }

    public int resumes() { return resumes; }

    void beginClimb(BlockPos feet, boolean resuming) {
        climbing = true;
        interrupted = false;
        if (resuming) {
            resumes++;
            note(feet);
        }
        if (!resuming || climbColumn == null) {
            climbColumn = new BlockPos(feet.getX(), 0, feet.getZ());
            if (!resuming) resumes = 0;
        }
    }

    void endClimb(boolean interruptedFromOutside) {
        climbing = false;
        interrupted = interruptedFromOutside;
    }

    private static long column(BlockPos cell) { return new BlockPos(cell.getX(), 0, cell.getZ()).asLong(); }
}
