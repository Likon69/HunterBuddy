package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.List;
import net.minecraft.util.math.BlockPos;

public final class HunterCruiseAltitude {
    private static final int PREFERRED_Y = 112;
    private static final int MINIMUM_Y = 64;
    private static final int PREFERRED_LOW_Y = 104;
    private static final int PREFERRED_HIGH_Y = 120;
    private static final int CEILING_MARGIN_Y = 124;
    private static final int LOADED_SAMPLE_BLOCKS = 16;
    private final WorldReader world;

    public HunterCruiseAltitude(WorldReader world) { this.world = world; }

    public int choose(List<HunterGroundPoint> path, int feetY) {
        int fallback = Math.max(feetY, MINIMUM_Y);
        try {
            HunterGroundPoint arrival = lastLoaded(path, fallback);
            if (arrival == null) return fallback;
            for (int offset = 0; offset <= PREFERRED_Y - PREFERRED_LOW_Y; offset++) {
                if (clear(arrival, PREFERRED_Y + offset)) return PREFERRED_Y + offset;
                if (clear(arrival, PREFERRED_Y - offset)) return PREFERRED_Y - offset;
            }
            for (int offset = PREFERRED_Y - PREFERRED_LOW_Y + 1; offset <= PREFERRED_Y - MINIMUM_Y; offset++) {
                int lower = PREFERRED_Y - offset;
                int upper = PREFERRED_Y + offset;
                if (upper <= CEILING_MARGIN_Y && clear(arrival, upper)) return upper;
                if (lower >= MINIMUM_Y && clear(arrival, lower)) return lower;
            }
        } catch (RuntimeException ex) { return fallback; }
        return fallback;
    }

    private HunterGroundPoint lastLoaded(List<HunterGroundPoint> path, int y) {
        for (int i = path.size() - 1; i >= 0; i--) {
            HunterGroundPoint to = path.get(i);
            HunterGroundPoint from = path.get(Math.max(0, i - 1));
            int samples = Math.max(1, (int) Math.ceil(from.distanceTo(to) / LOADED_SAMPLE_BLOCKS));
            for (int sample = samples; sample >= 0; sample--) {
                double fraction = (double) sample / samples;
                HunterGroundPoint point = new HunterGroundPoint(from.x() + (to.x() - from.x()) * fraction,
                    from.z() + (to.z() - from.z()) * fraction);
                if (world.loaded(BlockPos.ofFloored(point.x(), y, point.z()))) return point;
            }
        }
        return null;
    }

    private boolean clear(HunterGroundPoint arrival, int y) {
        BlockPos cell = BlockPos.ofFloored(arrival.x(), y, arrival.z());
        if (!world.loaded(cell)) return false;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int dy = -1; dy <= 2; dy++) {
            BlockPos sample = cell.add(dx, dy, dz);
            if (!world.inBounds(sample) || !world.loaded(sample) || !world.state(sample).isAir()) return false;
        }
        return true;
    }

    public static int cruiseY(HunterDimension dimension, HunterSettings settings, WorldReader world, List<HunterGroundPoint> path, int feetY) {
        return dimension == HunterDimension.OVERWORLD ? settings.integer("overworld-cruise-y")
            : new HunterCruiseAltitude(world).choose(path, feetY);
        }

}
