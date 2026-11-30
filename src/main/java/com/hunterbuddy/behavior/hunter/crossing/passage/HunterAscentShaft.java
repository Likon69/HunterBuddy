package com.hunterbuddy.behavior.hunter.crossing.passage;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.util.math.BlockPos;

public final class HunterAscentShaft {
    private final Set<Long> columns = new HashSet<>();

    public void note(BlockPos cell) { columns.add(column(cell)); }

    public boolean contains(BlockPos cell) { return columns.contains(column(cell)); }

    public void clear() { columns.clear(); }

    private static long column(BlockPos cell) { return new BlockPos(cell.getX(), 0, cell.getZ()).asLong(); }
}
