package com.hunterbuddy.behavior.hunter.route.orders;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CampfireBlock;
import net.minecraft.registry.tag.BlockTags;

public final class HunterHarmfulBlock {
    private HunterHarmfulBlock() {}

    public static boolean harms(BlockState state) {
        return state.isIn(BlockTags.FIRE) || state.isOf(Blocks.MAGMA_BLOCK) || state.isIn(BlockTags.CAMPFIRES) && state.get(CampfireBlock.LIT);
    }
}
