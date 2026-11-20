package com.hunterbuddy.behavior.hunter.crossing.passage;

import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;

public final class HunterCrossingHold {
    private boolean regear;
    private BlockPos chunk;

    void waitForRegear(Consumer<String> log) {
        if (!regear) log.accept("CROSSING_HOLD start reason=regear");
        regear = true;
    }

    public void regearDone(Consumer<String> log) {
        if (regear) log.accept("CROSSING_HOLD clear reason=regear-done");
        regear = false;
    }

    void waitForChunk(BlockPos point, Consumer<String> log) {
        if (chunk == null) log.accept("CROSSING_HOLD start reason=chunk-in-view");
        chunk = point;
    }

    boolean held(Predicate<BlockPos> loaded, Consumer<String> log) {
        if (chunk != null && loaded.test(chunk)) {
            log.accept("CROSSING_HOLD clear reason=chunk-loaded");
            chunk = null;
        }
        return regear || chunk != null;
    }
}
