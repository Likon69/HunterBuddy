package com.hunterbuddy.behavior.hunter;

import net.minecraft.util.math.BlockPos;

public interface HunterPlayerView {
    boolean present();
    float yaw();
    double x();
    double z();
    BlockPos feet();
    int viewDistance();
    String dimensionKey();
    boolean loadedRadiusOne();
    boolean underCeiling();
    HunterGroundBelow.Floor floorBelow(BlockPos feet);
    boolean loaded(BlockPos point);
    boolean paletteChunksEnabled();
    int obsidian();
    int usableFlintAndSteel();
    int obsidianPickaxes();
    long nowMs();
    long epochMs();
}
