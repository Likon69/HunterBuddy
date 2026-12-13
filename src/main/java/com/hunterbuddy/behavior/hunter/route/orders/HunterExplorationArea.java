package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGridBits;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import net.minecraft.util.math.BlockPos;

public record HunterExplorationArea(HunterDimension dimension, HunterGridBits.Rect bounds) {
    public HunterExplorationArea {
        if (dimension == null || bounds == null || bounds.minX() > bounds.maxX() || bounds.minZ() > bounds.maxZ())
            throw new IllegalArgumentException("Invalid exploration area");
    }

    public boolean contains(long cell) { return bounds.contains(HunterCell.x(cell), HunterCell.z(cell)); }

    public boolean containsNeighbourhood(long cell) {
        int x = HunterCell.x(cell), z = HunterCell.z(cell);
        return x > bounds.minX() && x < bounds.maxX() && z > bounds.minZ() && z < bounds.maxZ();
    }

    public boolean contains(BlockPos position) { return bounds.contains(position.getX() >> 4, position.getZ() >> 4); }
}
