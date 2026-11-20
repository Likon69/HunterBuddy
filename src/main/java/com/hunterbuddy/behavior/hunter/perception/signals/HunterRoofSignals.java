package com.hunterbuddy.behavior.hunter.perception.signals;

import com.hunterbuddy.behavior.hunter.perception.chunks.HunterChunkSnapshot;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.List;
import net.minecraft.util.collection.PackedIntegerArray;
import net.minecraft.world.chunk.ChunkSection;

public final class HunterRoofSignals {
    public List<HunterSignal> scan(HunterChunkSnapshot chunk, ChunkEra era) {
        if (chunk.dimension() != HunterDimension.NETHER) return List.of();
        int bits = Integer.SIZE - Integer.numberOfLeadingZeros(chunk.height());
        PackedIntegerArray heights = chunk.worldSurface().length == 0 ? null : new PackedIntegerArray(bits, 256, chunk.worldSurface());
        HunterSignalAccumulator signals = new HunterSignalAccumulator(chunk.seenAt(), era);
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            int top = heights == null ? 128 : heights.get(z * 16 + x) + chunk.bottomY();
            if (heights != null && top < 128) signals.add(HunterSignal.Kind.ROOF_HOLE, chunk.x() * 16 + x, 127, chunk.z() * 16 + z);
            int placed = top > 128 ? top - 1 : placed(chunk, x, z);
            if (placed >= 128) signals.add(HunterSignal.Kind.ROOF_BLOCK, chunk.x() * 16 + x, placed, chunk.z() * 16 + z);
        }
        return signals.signals();
    }

    private int placed(HunterChunkSnapshot chunk, int x, int z) {
        for (int index = chunk.sections().size() - 1; index >= 0; index--) {
            int bottom = chunk.bottomY() + index * 16;
            if (bottom < 128 || bottom >= 256) continue;
            ChunkSection section = chunk.sections().get(index);
            if (section.isEmpty()) continue;
            for (int y = 15; y >= 0; y--) if (!section.getBlockState(x, y, z).isAir()) return bottom + y;
        }
        return -1;
    }
}
