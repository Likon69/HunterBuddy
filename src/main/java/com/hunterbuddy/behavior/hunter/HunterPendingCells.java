package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.mc.WorldReader;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.util.math.BlockPos;

final class HunterPendingCells {
    static final int PENDING_TICKS = 10;
    private final WorldReader world;
    private final Map<BlockPos, Long> sentAt = new HashMap<>();

    HunterPendingCells(WorldReader world) {
        this.world = world;
    }

    void add(BlockPos cell, long tick) {
        sentAt.put(cell.toImmutable(), tick);
    }

    boolean pending(BlockPos cell, long tick) {
        Long sent = sentAt.get(cell);
        return sent != null && stillPending(cell, sent, tick);
    }

    boolean anyPending(long tick) {
        sentAt.entrySet().removeIf(entry -> !stillPending(entry.getKey(), entry.getValue(), tick));
        return !sentAt.isEmpty();
    }

    void clear() {
        sentAt.clear();
    }

    private boolean stillPending(BlockPos cell, long sent, long tick) {
        return tick - sent < PENDING_TICKS && world.state(cell).isReplaceable();
    }
}
