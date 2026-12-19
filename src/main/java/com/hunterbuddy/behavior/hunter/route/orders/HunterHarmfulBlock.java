package com.hunterbuddy.behavior.hunter.route.orders;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class HunterHarmfulBlock {
    private HunterHarmfulBlock() {}

    public static boolean harms(BlockState state) {
        return state.is(BlockTags.FIRE) || state.is(Blocks.MAGMA_BLOCK) || state.is(BlockTags.CAMPFIRES) && state.getValue(CampfireBlock.LIT);
    }
}
