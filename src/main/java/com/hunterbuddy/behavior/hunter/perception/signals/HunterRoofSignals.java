package com.hunterbuddy.behavior.hunter.perception.signals;

import com.hunterbuddy.behavior.hunter.perception.chunks.HunterChunkSnapshot;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.List;
import java.util.Set;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

public final class HunterRoofSignals {
    private static final Set<Block> NATURAL_ROOF_BLOCKS = Set.of(Blocks.BROWN_MUSHROOM, Blocks.RED_MUSHROOM);

    public List<HunterSignal> scan(HunterChunkSnapshot chunk, ChunkEra era) {
        if (chunk.dimension() != HunterDimension.NETHER) return List.of();
        int bits = Integer.SIZE - Integer.numberOfLeadingZeros(chunk.height());
        SimpleBitStorage heights = chunk.worldSurface().length == 0 ? null : new SimpleBitStorage(bits, 256, chunk.worldSurface());
        HunterSignalAccumulator signals = new HunterSignalAccumulator(chunk.seenAt(), era);
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            int top = heights == null ? 128 : heights.get(z * 16 + x) + chunk.bottomY();
            if (heights != null && top < 128) signals.add(HunterSignal.Kind.ROOF_HOLE, chunk.x() * 16 + x, 127, chunk.z() * 16 + z);
            int placed = placedBlock(chunk, x, z, top);
            if (placed >= 128) signals.add(HunterSignal.Kind.ROOF_BLOCK, chunk.x() * 16 + x, placed, chunk.z() * 16 + z);
        }
        return signals.signals();
    }

    private int placedBlock(HunterChunkSnapshot chunk, int x, int z, int top) {
        boolean claimedPlaced = top > 128 && placedState(stateAt(chunk, x, top - 1, z));
        return claimedPlaced ? top - 1 : placed(chunk, x, z);
    }

    private static boolean placedState(BlockState state) { return !state.isAir() && !NATURAL_ROOF_BLOCKS.contains(state.getBlock()); }

    private static BlockState stateAt(HunterChunkSnapshot chunk, int x, int y, int z) {
        int local = y - chunk.bottomY();
        return chunk.sections().get(local >> 4).getBlockState(x, local & 15, z);
    }

    private int placed(HunterChunkSnapshot chunk, int x, int z) {
        for (int index = chunk.sections().size() - 1; index >= 0; index--) {
            int bottom = chunk.bottomY() + index * 16;
            if (bottom < 128 || bottom >= 256) continue;
            LevelChunkSection section = chunk.sections().get(index);
            if (section.hasOnlyAir()) continue;
            for (int y = 15; y >= 0; y--) if (placedState(section.getBlockState(x, y, z))) return bottom + y;
        }
        return -1;
    }
}
