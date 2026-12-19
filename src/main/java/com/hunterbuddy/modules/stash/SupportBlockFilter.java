package com.hunterbuddy.modules.stash;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;

public final class SupportBlockFilter {
    private static final int DEEP_SUPPORT_OFFSET = 2;

    private final StashFilterSettings settings;

    public SupportBlockFilter(StashFilterSettings settings) {
        this.settings = settings;
    }

    public boolean isNearBlacklisted(Level world, BlockEntity entity) {
        List<Block> blacklist = settings.blacklistedSupportBlocks.get();
        if (blacklist.isEmpty()) return false;
        BlockPos position = entity.getBlockPos();
        if (isListed(world, position.below(), blacklist) || isListed(world, position.below(DEEP_SUPPORT_OFFSET), blacklist)) {
            return true;
        }
        return isWallMounted(entity) && hasListedNeighbor(world, position, blacklist);
    }

    private static boolean isWallMounted(BlockEntity entity) {
        return entity instanceof BannerBlockEntity || entity instanceof SignBlockEntity;
    }

    private static boolean hasListedNeighbor(Level world, BlockPos position, List<Block> blacklist) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (isListed(world, position.relative(side), blacklist)) return true;
        }
        return false;
    }

    private static boolean isListed(Level world, BlockPos position, List<Block> blacklist) {
        return blacklist.contains(world.getBlockState(position).getBlock());
    }
}
