package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalSite;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.mc.flight.FlightTerrain;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;

public final class HunterLandingFloorSearch {
    public static final int RADIUS = 8;
    private static final int LAYERS = 120;

    private HunterLandingFloorSearch() {}

    public static BlockPos near(WorldReader world, BlockPos center) { return nearAccepting(world, center, cell -> true); }

    public static BlockPos nearAccepting(WorldReader world, BlockPos center, Predicate<BlockPos> accepts) {
        HunterDimension dimension = HunterDimension.from(world.identity().dimensionKey());
        return scan(center, -1, RADIUS, floorAt(world, cell -> flightCanTake(dimension, center.getY(), cell.getY()), accepts));
    }

    static boolean flightCanTake(HunterDimension dimension, int centerY, int cellY) {
        return dimension != HunterDimension.NETHER || HunterDimension.NETHER.openSky(centerY) || !HunterDimension.NETHER.openSky(cellY);
    }

    public static BlockPos band(WorldReader world, BlockPos center, int inner, int outer) { return bandAccepting(world, center, inner, outer, cell -> true); }

    public static BlockPos bandAccepting(WorldReader world, BlockPos center, int inner, int outer, Predicate<BlockPos> accepts) {
        HunterDimension dimension = HunterDimension.from(world.identity().dimensionKey());
        return scan(center, inner, outer, floorAt(world, cell -> flightCanTake(dimension, center.getY(), cell.getY()), accepts));
    }

    private static Predicate<BlockPos> floorAt(WorldReader world, Predicate<BlockPos> takeable, Predicate<BlockPos> accepts) {
        return floorAt(landingFloor(world), takeable, accepts);
    }

    static Predicate<BlockPos> floorAt(Predicate<BlockPos> landingFloor, Predicate<BlockPos> takeable, Predicate<BlockPos> accepts) {
        return landingFloor.and(takeable).and(accepts);
    }

    private static Predicate<BlockPos> landingFloor(WorldReader world) {
        return pos -> world.inBounds(pos) && world.loaded(pos) && world.state(pos).isAir() && FlightTerrain.landing(pos, world)
            && HunterPortalSite.dry(world, pos) && !HunterHarmfulBlock.harms(world.state(pos.down()));
    }

    static BlockPos scan(BlockPos center, int inner, int outer, Predicate<BlockPos> floor) {
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int dx = -outer; dx <= outer; dx++) for (int dz = -outer; dz <= outer; dz++) {
            if (Math.max(Math.abs(dx), Math.abs(dz)) <= inner) continue;
            for (int layer = 0; layer < LAYERS; layer++) {
                int dy = layer == 0 ? 0 : (layer + 1) / 2 * (layer % 2 == 1 ? -1 : 1);
                BlockPos pos = new BlockPos(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                double distance = center.getSquaredDistance(pos);
                if (distance >= bestDistance) continue;
                if (floor.test(pos)) {
                    best = pos;
                    bestDistance = distance;
                }
            }
        }
        return best;
    }
}
