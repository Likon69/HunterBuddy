package com.hunterbuddy.behavior.hunter;

import java.util.Map;
import java.util.TreeMap;

record HunterSeedCensus(HunterNavigation navigation, HunterRouteRegions regions, HunterDimension dimension) {
    private static final int REACH = 2;
    private static final int BLOCKS = 16;

    String describe(HunterGrid grid, long center, long player) {
        Map<String, Integer> kinds = new TreeMap<>();
        int notReady = 0;
        for (int dx = -REACH; dx <= REACH; dx++) for (int dz = -REACH; dz <= REACH; dz++) {
            int x = HunterCell.x(center) + dx;
            int z = HunterCell.z(center) + dz;
            HunterCellKnowledge knowledge = navigation.knowledge(grid, dimension, HunterCell.key(x, z));
            kinds.merge(knowledge.source() + ":" + navigation.era(grid, dimension, x, z), 1, Integer::sum);
            if (!regions.regionReady(dimension, x * BLOCKS + BLOCKS / 2.0, z * BLOCKS + BLOCKS / 2.0)) notReady++;
        }
        return "around=" + kinds + " regionsNotReady=" + notReady
            + " centerFromPlayer=" + (HunterCell.x(center) - HunterCell.x(player)) + "," + (HunterCell.z(center) - HunterCell.z(player));
    }
}
