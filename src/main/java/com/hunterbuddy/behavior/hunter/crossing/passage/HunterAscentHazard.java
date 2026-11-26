package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.resource.Outputs;
import com.hunterbuddy.util.Rockets;

final class HunterAscentHazard {
    private static final int REOPEN_AIRBORNE_GRACE_TICKS = 20;

    private long readAt = Long.MIN_VALUE;
    private HunterAscentColumn.Reading reading;
    private String hazard;

    void reset() { readAt = Long.MIN_VALUE; }

    HunterAscentColumn.Reading reading() { return reading; }

    String check(HunterAscentRun run, WorldReader world, Outputs outputs, Sensors sensors) {
        long tick = outputs.nativeTick();
        if (readAt == tick) return hazard;
        readAt = tick;
        reading = HunterAscentColumn.read(world);
        hazard = evaluate(run, world, outputs, sensors);
        return hazard;
    }

    private String evaluate(HunterAscentRun run, WorldReader world, Outputs outputs, Sensors sensors) {
        long tick = outputs.nativeTick();
        boolean wet = reading.water() || sensors.inWater() || sensors.submerged();
        if (!wet && !sensors.gliding() && !sensors.onGround() && tick - run.reopenStartTick() >= REOPEN_AIRBORNE_GRACE_TICKS) return "falling";
        if (!wet && !sensors.gliding() && !run.canReopen()) return "glide-closed";
        if (reading.skyBlocks() == HunterAscentColumn.UNKNOWN_BLOCKS) return "column-unloaded";
        if (reading.lava()) return "lava-near-the-body-or-in-column";
        if (run.miningFailed()) return "mining-above-failed";
        if (reading.solid() != null && outputs.mining().vanilla(reading.solid())) return "vanilla-mined-block-above";
        if (run.solidAge(reading.solid(), tick) > HunterAscentCheck.BREAK_LIMIT_TICKS) return "block-stays-above";
        int needed = HunterAscentCheck.rocketsNeeded(reading, run.ticksPerBlock(), run.handoffBlocks());
        int have = world.countMatching(Rockets::isPlain);
        if (have < needed) return "rockets-short have=" + have + " needed=" + needed;
        return stalled(reading.solid() != null, tick, run.bestTick(), run.stallTicks()) ? "no-height-gain" : null;
    }

    static boolean stalled(boolean solidAbove, long tick, long bestTick, int stallTicks) { return !solidAbove && tick - bestTick > stallTicks; }
}
