package com.hunterbuddy.behavior.hunter.crossing.passage;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.util.math.BlockPos;

final class HunterAscentMined {
    private final Set<BlockPos> confirmed = new HashSet<>();
    private final Consumer<String> log;

    HunterAscentMined(Consumer<String> log) { this.log = log; }

    void confirm(BlockPos pos) { confirmed.add(pos.toImmutable()); }

    void reset() { confirmed.clear(); }

    int noteSeen(List<BlockPos> ceiling, int feetY) {
        confirmed.removeIf(pos -> pos.getY() < feetY);
        int replaced = 0;
        for (BlockPos pos : ceiling) {
            if (!confirmed.remove(pos)) continue;
            replaced++;
            log.accept("ROCKET_ASCENT stage=replaced dy=" + (pos.getY() - feetY));
        }
        return replaced;
    }
}
