package com.hunterbuddy.modules.vanityesp;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;

final class VaultRegistry {
    private final Map<Long, Set<BlockPos>> byChunk = new HashMap<>();

    void clear() {
        byChunk.clear();
    }

    List<BlockPos> all() {
        List<BlockPos> positions = new ArrayList<>();
        byChunk.values().forEach(positions::addAll);
        return positions;
    }

    void forget(long chunkKey) {
        byChunk.remove(chunkKey);
    }

    void scan(LevelChunk chunk) {
        Set<BlockPos> found = new HashSet<>();
        for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
            if (isOminousVault(blockEntity.getBlockState())) {
                found.add(blockEntity.getBlockPos());
            }
        }
        if (!found.isEmpty()) {
            byChunk.put(chunk.getPos().toLong(), found);
        }
    }

    void recheck(Level world) {
        byChunk.values().forEach(positions -> positions.removeIf(pos -> !isOminousVault(world.getBlockState(pos))));
        byChunk.values().removeIf(Set::isEmpty);
    }

    private static boolean isOminousVault(BlockState state) {
        return state.is(Blocks.VAULT) && state.hasProperty(BlockStateProperties.OMINOUS) && state.getValue(BlockStateProperties.OMINOUS);
    }
}
