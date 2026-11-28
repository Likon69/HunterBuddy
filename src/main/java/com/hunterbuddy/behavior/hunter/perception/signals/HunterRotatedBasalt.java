package com.hunterbuddy.behavior.hunter.perception.signals;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.Direction;

public final class HunterRotatedBasalt {
    private HunterRotatedBasalt() {}

    public static boolean of(BlockState state) {
        return state.isOf(Blocks.BASALT) && state.contains(Properties.AXIS) && rotated(state.get(Properties.AXIS));
    }

    static boolean rotated(Direction.Axis axis) { return axis != Direction.Axis.Y; }
}
