package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalSite;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.mc.flight.FlightTerrain;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;

public final class HunterLandingFloorSearch {
    private static final int WINDOW = 17;
    private static final int LAYERS = 120;

    private HunterLandingFloorSearch() {}

    public static BlockPos near(WorldReader world, BlockPos center) {
        HunterDimension dimension = HunterDimension.from(world.identity().dimensionKey());
        return near(world, center, cell -> flightCanTake(dimension, center.getY(), cell.getY()));
    }

    static boolean flightCanTake(HunterDimension dimension, int centerY, int cellY) {
        return dimension != HunterDimension.NETHER || HunterDimension.NETHER.openSky(centerY) || !HunterDimension.NETHER.openSky(cellY);
    }

    static BlockPos near(WorldReader world, BlockPos center, Predicate<BlockPos> takeable) {
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int next = 0; next < WINDOW * WINDOW * LAYERS; next++) {
            int layer = next / (WINDOW * WINDOW);
            int dy = layer == 0 ? 0 : (layer + 1) / 2 * (layer % 2 == 1 ? -1 : 1);
            BlockPos pos = new BlockPos(center.getX() + next % WINDOW - WINDOW / 2, center.getY() + dy, center.getZ() + next / WINDOW % WINDOW - WINDOW / 2);
            double distance = center.getSquaredDistance(pos);
            if (distance >= bestDistance) continue;
            if (takeable.test(pos) && world.inBounds(pos) && world.loaded(pos) && world.state(pos).isAir() && FlightTerrain.landing(pos, world) && HunterPortalSite.dry(world, pos) && !HunterHarmfulBlock.harms(world.state(pos.down()))) {
                best = pos;
                bestDistance = distance;
            }
        }
        return best;
    }
}
