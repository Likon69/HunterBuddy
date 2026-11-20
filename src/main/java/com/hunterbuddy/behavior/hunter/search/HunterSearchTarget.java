package com.hunterbuddy.behavior.hunter.search;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.List;
import net.minecraft.util.math.BlockPos;

public record HunterSearchTarget(Kind kind, HunterDimension dimension, int chunkX, int chunkZ, String id, List<String> members) {
    static final int MAX_MEMBERS = 64;

    public enum Kind { ISLAND, CONVERGE, PARALLEL, USER_LINE }

    public HunterSearchTarget {
        members = members == null ? List.of() : List.copyOf(members);
    }

    boolean valid() {
        return kind != null && dimension != null && id != null && !members.isEmpty() && members.size() <= MAX_MEMBERS;
    }

    public BlockPos point(int y) { return new BlockPos(chunkX * 16 + 8, y, chunkZ * 16 + 8); }

    double distance(double playerX, double playerZ) { return Math.hypot(chunkX * 16.0 + 8 - playerX, chunkZ * 16.0 + 8 - playerZ); }
}
