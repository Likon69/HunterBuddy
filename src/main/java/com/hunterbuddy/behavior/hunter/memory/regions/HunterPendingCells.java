package com.hunterbuddy.behavior.hunter.memory.regions;

import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.util.math.BlockPos;

public final class HunterPendingCells {
    public static final int PENDING_TICKS = 10;
    private final WorldReader world;
    private final Map<BlockPos, Long> sentAt = new HashMap<>();
    private int sent;

    public HunterPendingCells(WorldReader world) {
        this.world = world;
    }

    public void add(BlockPos cell, long tick) {
        sentAt.put(cell.toImmutable(), tick);
        sent++;
    }

    public int sentCount() { return sent; }

    public void resetCount() { sent = 0; }

    public boolean pending(BlockPos cell, long tick) {
        Long sent = sentAt.get(cell);
        return sent != null && stillPending(cell, sent, tick);
    }

    public boolean anyPending(long tick) {
        sentAt.entrySet().removeIf(entry -> !stillPending(entry.getKey(), entry.getValue(), tick));
        return !sentAt.isEmpty();
    }

    public void clear() {
        sentAt.clear();
    }

    private boolean stillPending(BlockPos cell, long sent, long tick) {
        return tick - sent < PENDING_TICKS && world.state(cell).isReplaceable();
    }
}
