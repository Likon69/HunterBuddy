package com.hunterbuddy.modules.rotationdetector;

import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

final class SidewaysBlockMatcher {
    private final RotationDetectorOptions options;

    SidewaysBlockMatcher(RotationDetectorOptions options) {
        this.options = options;
    }

    boolean isHorizontalUnnatural(BlockState state) {
        if (!state.hasProperty(BlockStateProperties.AXIS)) return false;
        if (state.getValue(BlockStateProperties.AXIS) == Direction.Axis.Y) return false;
        return isEnabledLog(state) || isEnabledBasalt(state) || isEnabledPurpur(state)
            || isEnabledHay(state) || isEnabledDeepslate(state);
    }

    private boolean isEnabledLog(BlockState state) {
        return options.logs.get() && (state.is(BlockTags.LOGS) || state.is(Blocks.BAMBOO_BLOCK));
    }

    private boolean isEnabledBasalt(BlockState state) {
        return options.basalt.get() && (state.is(Blocks.BASALT) || state.is(Blocks.POLISHED_BASALT));
    }

    private boolean isEnabledPurpur(BlockState state) {
        return options.purpurPillars.get() && state.is(Blocks.PURPUR_PILLAR);
    }

    private boolean isEnabledHay(BlockState state) {
        return options.hayBlocks.get() && state.is(Blocks.HAY_BLOCK);
    }

    private boolean isEnabledDeepslate(BlockState state) {
        return options.deepslate.get() && state.is(Blocks.DEEPSLATE);
    }
}
