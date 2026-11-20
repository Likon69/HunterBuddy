package com.hunterbuddy.behavior.hunter.flight.anchor;

import net.minecraft.util.math.BlockPos;

public final class HunterAirPlatform {
    private BlockPos cell;

    public BlockPos cell() { return cell; }
    public boolean standing() { return cell != null; }
    public void standOn(BlockPos standCell) { cell = standCell; }
    public void leave() { cell = null; }
}
