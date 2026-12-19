package com.hunterbuddy.modules.scaffold;

import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;

final class ScaffoldBlocks {
    private static final FindItemResult NOTHING = new FindItemResult(-1, 0);

    private ScaffoldBlocks() {
    }

    static FindItemResult forRegear(RegearMode mode, boolean air) {
        if (!mode.hasFixedSlot()) return air ? InvUtils.find(ScaffoldBlocks::isRegearBlock, 0, 8) : InvUtils.findInHotbar(ScaffoldBlocks::isRegearBlock);
        ItemStack stack = Minecraft.getInstance().player.getInventory().getItem(mode.hotbarSlot());
        if (!isRegearBlock(stack)) return NOTHING;
        return new FindItemResult(mode.hotbarSlot(), stack.getCount());
    }

    static FindItemResult forTarget(BlockPos target, ScaffoldSettings settings, boolean air) {
        return air ? InvUtils.find(stack -> isPlaceableAt(stack, target, settings), 0, 8)
            : InvUtils.findInHotbar(stack -> isPlaceableAt(stack, target, settings));
    }

    private static boolean isRegearBlock(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem item)) return false;
        Block block = item.getBlock();
        return block != Blocks.ENDER_CHEST
            && block.defaultBlockState().isRedstoneConductor(Minecraft.getInstance().level, BlockPos.ZERO);
    }

    private static boolean isPlaceableAt(ItemStack stack, BlockPos target, ScaffoldSettings settings) {
        if (!(stack.getItem() instanceof BlockItem item)) return false;
        Block block = item.getBlock();
        return isAllowed(block, settings) && isFullCubeAt(block, target) && !fallsThrough(block, target);
    }

    private static boolean isAllowed(Block block, ScaffoldSettings settings) {
        boolean listed = settings.blocks.get().contains(block);
        return settings.blocksFilter.get() == ScaffoldSettings.ListMode.Whitelist ? listed : !listed;
    }

    private static boolean isFullCubeAt(Block block, BlockPos target) {
        BlockState state = block.defaultBlockState();
        return Block.isShapeFullBlock(state.getCollisionShape(Minecraft.getInstance().level, target));
    }

    private static boolean fallsThrough(Block block, BlockPos target) {
        BlockState atTarget = Minecraft.getInstance().level.getBlockState(target);
        return block instanceof FallingBlock && FallingBlock.isFree(atTarget);
    }
}
