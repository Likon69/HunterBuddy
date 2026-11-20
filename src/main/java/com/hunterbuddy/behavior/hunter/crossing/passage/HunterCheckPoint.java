package com.hunterbuddy.behavior.hunter.crossing.passage;

import net.minecraft.util.math.BlockPos;

public record HunterCheckPoint(double x, double y, double z) {
    public BlockPos block() { return new BlockPos((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)); }
    public double chebyshev(HunterCheckPoint other) { return Math.max(Math.abs(x - other.x), Math.abs(z - other.z)); }
    public HunterCheckPoint overworld() { return new HunterCheckPoint(x * 8, y, z * 8); }
    public static HunterCheckPoint at(BlockPos pos) { return new HunterCheckPoint(pos.getX(), pos.getY(), pos.getZ()); }
}
