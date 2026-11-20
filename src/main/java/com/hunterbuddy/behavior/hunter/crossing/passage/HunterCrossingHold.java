package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.function.Consumer;
import net.minecraft.util.math.BlockPos;

public final class HunterCrossingHold {
    private final WorldReader world;
    private final Consumer<String> log;

    public HunterCrossingHold(WorldReader world, Consumer<String> log) { this.world = world; this.log = log; }
    private boolean stayAfterUserCrossing;
    private boolean crossingRefused;
    private String crossingRefusal;
    private boolean regear;
    private BlockPos chunk;

    void waitForRegear(Consumer<String> log) {
        if (!regear) log.accept("CROSSING_HOLD start reason=regear");
        regear = true;
    }

    public void regearDone() {
        if (regear) log.accept("CROSSING_HOLD clear reason=regear-done");
        regear = false;
    }

    void waitForChunk(BlockPos point, Consumer<String> log) {
        if (chunk == null) log.accept("CROSSING_HOLD start reason=chunk-in-view");
        chunk = point;
    }

    public boolean held() {
        if (chunk != null && world.loaded(chunk)) {
            log.accept("CROSSING_HOLD clear reason=chunk-loaded");
            chunk = null;
        }
        return regear || chunk != null;
    }

    public boolean crossingRefused() { return crossingRefused; }
    public String crossingRefusal() { return crossingRefusal; }
    public boolean stayAfterUserCrossing() { return stayAfterUserCrossing; }
    public void noteCrossingRefused(boolean value) { crossingRefused = value; }
    public void noteCrossingRefusal(String value) { crossingRefusal = value; }
    public void noteStayAfterUserCrossing(boolean value) { stayAfterUserCrossing = value; }

}
