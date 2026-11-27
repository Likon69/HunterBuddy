package com.hunterbuddy.behavior.hunter.crossing.passage;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.util.math.BlockPos;

final class HunterAscentPinned {
    private final Consumer<String> log;
    private long lastGainTick;
    private boolean noted;

    HunterAscentPinned(Consumer<String> log) { this.log = log; }

    void begin(long tick) {
        lastGainTick = tick;
        noted = false;
    }

    void gain(long tick) {
        lastGainTick = tick;
        noted = false;
    }

    boolean pinned(long tick) { return tick - lastGainTick > HunterAscentCheck.PIN_WINDOW_TICKS; }

    void note(long tick, List<BlockPos> ceiling, int feetX, int feetY, int feetZ) {
        if (!pinned(tick) || noted) return;
        noted = true;
        StringBuilder cells = new StringBuilder();
        for (BlockPos pos : ceiling) cells.append(pos.getX() - feetX).append(',').append(pos.getY() - feetY).append(',').append(pos.getZ() - feetZ).append(' ');
        log.accept("ROCKET_ASCENT stage=pinned window=" + HunterAscentCheck.PIN_WINDOW_TICKS + " cells=" + cells.toString().trim());
    }
}
