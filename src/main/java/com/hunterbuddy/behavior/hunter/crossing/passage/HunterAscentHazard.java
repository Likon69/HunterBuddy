package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.resource.Outputs;
import com.hunterbuddy.util.Rockets;
import net.minecraft.util.math.BlockPos;

final class HunterAscentHazard {
    private long readAt = Long.MIN_VALUE;
    private HunterAscentColumn.Reading reading;
    private String hazard;

    void reset() { readAt = Long.MIN_VALUE; }

    HunterAscentColumn.Reading reading() { return reading; }

    static boolean pinnedWithNothingAbove(boolean pinned, boolean ceilingEmpty) { return pinned && ceilingEmpty; }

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
        if (reading.skyBlocks() == HunterAscentColumn.UNKNOWN_BLOCKS) return "column-unloaded";
        if (reading.lava()) return "lava-near-the-body-or-in-column";
        if (!run.rocketRefusal().isEmpty()) return run.rocketRefusal();
        if (pinnedWithNothingAbove(run.pinned(tick), reading.ceiling().isEmpty())) return "pinned-with-nothing-above";
        if (run.miningFailed()) return "mining-above-failed";
        BlockPos target = run.target();
        if (target != null && run.solidAge(target, tick) > HunterAscentCheck.breakBudgetTicks(world, target)) return "block-stays-above";
        int needed = HunterAscentCheck.rocketsNeeded(reading, run.ticksPerBlock(), run.handoffBlocks(), HunterRocketPush.expectedTicks(HunterRocketPush.duration(world)));
        int have = world.countMatching(Rockets::isPlain);
        if (have < needed) return "rockets-short have=" + have + " needed=" + needed;
        return null;
    }
}
