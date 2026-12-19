package com.hunterbuddy.modules.scaffold;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;

record PlacementTarget(BlockPos position, BlockHitResult hit) {}
