package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class HunterSelectionBand {
    private HunterSelectionBand() {}

    public static Set<Long> regionsAround(Map<String, HunterTrailMap.Branch> branches, double closing) {
        Set<Long> regions = new HashSet<>();
        for (HunterTrailMap.Branch branch : branches.values()) {
            int radius = HunterSelectionCorridor.reach(branch.width() + HunterSelectionCorridor.BAND_MARGIN) + (int) Math.ceil(Math.min(closing, branch.width() / 2)) + HunterBandMask.BORDER;
            for (long cell : branch.line()) {
                for (int rx = Math.floorDiv(HunterCell.x(cell) - radius, HunterRegion.CHUNKS); rx <= Math.floorDiv(HunterCell.x(cell) + radius, HunterRegion.CHUNKS); rx++) {
                    for (int rz = Math.floorDiv(HunterCell.z(cell) - radius, HunterRegion.CHUNKS); rz <= Math.floorDiv(HunterCell.z(cell) + radius, HunterRegion.CHUNKS); rz++) {
                        regions.add(HunterCell.key(rx, rz));
                    }
                }
            }
        }
        return regions;
    }
}
