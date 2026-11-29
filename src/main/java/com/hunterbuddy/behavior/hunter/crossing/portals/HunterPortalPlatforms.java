package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.util.math.BlockPos;

public final class HunterPortalPlatforms {
    private static final int KEPT = 8;
    private static final int VERTICAL_REACH = 4;
    private final List<Entry> entries = new ArrayList<>();

    private record Entry(HunterDimension dimension, BlockPos support) {}

    public void note(HunterDimension dimension, BlockPos support) {
        entries.removeIf(entry -> entry.dimension() == dimension && entry.support().equals(support));
        entries.add(new Entry(dimension, support.toImmutable()));
        if (entries.size() > KEPT) entries.removeFirst();
    }

    public Optional<BlockPos> nearest(HunterDimension dimension, BlockPos feet, int horizontalReach) {
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Entry entry : entries) {
            if (entry.dimension() != dimension || Math.abs(entry.support().getY() + 1 - feet.getY()) > VERTICAL_REACH) continue;
            double distance = Math.hypot(entry.support().getX() - feet.getX(), entry.support().getZ() - feet.getZ());
            if (distance <= horizontalReach && distance < bestDistance) {
                best = entry.support();
                bestDistance = distance;
            }
        }
        return Optional.ofNullable(best);
    }

    public boolean isSupport(HunterDimension dimension, BlockPos support) {
        return entries.stream().anyMatch(entry -> entry.dimension() == dimension && entry.support().equals(support));
    }
}
