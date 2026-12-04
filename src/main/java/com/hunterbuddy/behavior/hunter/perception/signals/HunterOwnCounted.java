package com.hunterbuddy.behavior.hunter.perception.signals;

import java.util.Arrays;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;

public final class HunterOwnCounted {
    public HunterSignal without(HunterSignal signal, Predicate<HunterSignal> ours) {
        long[] blocks = signal.blocks();
        if (blocks == null) return signal;
        long[] kept = Arrays.stream(blocks).filter(packed -> !ours.test(at(signal, BlockPos.fromLong(packed)))).toArray();
        long removed = blocks.length - kept.length;
        if (removed == 0) return signal.withoutBlocks();
        long count = signal.count() - removed;
        if (count <= 0) return null;
        BlockPos example = new BlockPos(signal.x(), signal.y(), signal.z());
        if (kept.length > 0 && ours.test(at(signal, example))) example = BlockPos.fromLong(kept[0]);
        return new HunterSignal(signal.kind(), example.getX(), example.getY(), example.getZ(), signal.seenAt(), signal.era(), count, signal.entities(), signal.note(), null);
    }

    private HunterSignal at(HunterSignal signal, BlockPos pos) {
        return new HunterSignal(signal.kind(), pos.getX(), pos.getY(), pos.getZ(), signal.seenAt(), signal.era());
    }
}
