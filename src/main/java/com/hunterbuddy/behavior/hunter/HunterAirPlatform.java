package com.hunterbuddy.behavior.hunter;

import net.minecraft.util.math.BlockPos;

final class HunterAirPlatform {
    private BlockPos cell;

    BlockPos cell() { return cell; }
    boolean standing() { return cell != null; }
    void standOn(BlockPos standCell) { cell = standCell; }
    void leave() { cell = null; }
}
