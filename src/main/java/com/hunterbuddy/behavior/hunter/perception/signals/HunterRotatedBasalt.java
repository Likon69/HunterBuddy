package com.hunterbuddy.behavior.hunter.perception.signals;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class HunterRotatedBasalt {
    private HunterRotatedBasalt() {}

    public static boolean of(BlockState state) {
        return state.is(Blocks.BASALT) && state.hasProperty(BlockStateProperties.AXIS) && rotated(state.getValue(BlockStateProperties.AXIS));
    }

    static boolean rotated(Direction.Axis axis) { return axis != Direction.Axis.Y; }
}
