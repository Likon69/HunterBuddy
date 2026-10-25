package com.hunterbuddy.behavior.hunter;

import net.minecraft.util.math.BlockPos;

final class HunterCellText {
    private HunterCellText() {}

    static String of(BlockPos pos) {
        return pos.getX() + "," + pos.getY() + "," + pos.getZ();
    }
}
