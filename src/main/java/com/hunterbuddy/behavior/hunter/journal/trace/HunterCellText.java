package com.hunterbuddy.behavior.hunter.journal.trace;

import net.minecraft.util.math.BlockPos;

public final class HunterCellText {
    private HunterCellText() {}

    public static String of(BlockPos pos) {
        return pos.getX() + "," + pos.getY() + "," + pos.getZ();
    }
}
