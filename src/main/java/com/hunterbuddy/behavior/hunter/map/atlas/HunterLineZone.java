package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.function.LongPredicate;

public final class HunterLineZone {
    private HunterLineZone() {}

    public static boolean contains(String server, HunterDimension displayed, long cell) {
        return otherDimensionTrail(server, displayed, cell) || HunterAtlasMaps.atlas(server, displayed).inCorridor(cell);
    }

    public static boolean otherDimensionTrail(String server, HunterDimension displayed, long cell) {
        HunterDimension other = displayed.opposite();
        return covers(HunterAtlasMaps.atlas(server, other).terrain()::trailAt, other.project(1), cell);
    }

    static boolean covers(LongPredicate trail, double factor, long cell) {
        int baseX = (int) Math.floor(HunterCell.x(cell) / factor), baseZ = (int) Math.floor(HunterCell.z(cell) / factor);
        int span = factor >= 1 ? 1 : (int) Math.round(1 / factor);
        for (int dx = 0; dx < span; dx++) for (int dz = 0; dz < span; dz++) if (trail.test(HunterCell.key(baseX + dx, baseZ + dz))) return true;
        return false;
    }

    public static String describe(String server, HunterDimension displayed, long cell) {
        HunterDimension other = displayed.opposite();
        double factor = other.project(1);
        return "veil=" + HunterAtlasMaps.atlas(server, displayed).veilSize() + " otherTrailCell=" + (int) Math.floor(HunterCell.x(cell) / factor) + "," + (int) Math.floor(HunterCell.z(cell) / factor)
            + " otherTrail=" + otherDimensionTrail(server, displayed, cell) + " otherTiles=" + HunterAtlasMaps.atlas(server, other).terrain().tileCount();
    }
}
