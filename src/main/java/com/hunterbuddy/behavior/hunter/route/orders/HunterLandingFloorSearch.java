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

    public static BlockPos near(WorldReader world, BlockPos center) {
        HunterDimension dimension = HunterDimension.from(world.identity().dimensionKey());
        return near(world, center, cell -> flightCanTake(dimension, center.getY(), cell.getY()));
    }

    static boolean flightCanTake(HunterDimension dimension, int centerY, int cellY) {
        return dimension != HunterDimension.NETHER || HunterDimension.NETHER.openSky(centerY) || !HunterDimension.NETHER.openSky(cellY);
    }

    static BlockPos near(WorldReader world, BlockPos center, Predicate<BlockPos> takeable) {
        return scan(center, -1, RADIUS, floorAt(world, takeable));
    }

    private static Predicate<BlockPos> floorAt(WorldReader world, Predicate<BlockPos> takeable) {
        return pos -> takeable.test(pos) && world.inBounds(pos) && world.loaded(pos) && world.state(pos).isAir() && FlightTerrain.landing(pos, world)
            && HunterPortalSite.dry(world, pos) && !HunterHarmfulBlock.harms(world.state(pos.down()));
    }

    static BlockPos scan(BlockPos center, int inner, int outer, Predicate<BlockPos> floor) {
        Scan scan = new Scan(center, inner, outer, floor);
        scan.step(Integer.MAX_VALUE);
        return scan.best();
    }

    public static Scan bandScan(WorldReader world, BlockPos center, int inner, int outer) {
        HunterDimension dimension = HunterDimension.from(world.identity().dimensionKey());
        return new Scan(center, inner, outer, floorAt(world, cell -> flightCanTake(dimension, center.getY(), cell.getY())));
    }

    public static final class Scan {
        private final BlockPos center;
        private final int inner, outer;
        private final Predicate<BlockPos> floor;
        private int dx, dz;
        private BlockPos best;
        private double bestDistance = Double.MAX_VALUE;

        Scan(BlockPos center, int inner, int outer, Predicate<BlockPos> floor) {
            this.center = center;
            this.inner = inner;
            this.outer = outer;
            this.floor = floor;
            this.dx = -outer;
            this.dz = -outer;
        }

        public boolean step(int columns) {
            int left = columns;
            while (dx <= outer && left > 0) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) > inner) {
                    column();
                    left--;
                }
                if (++dz > outer) {
                    dz = -outer;
                    dx++;
                }
            }
            return dx > outer;
        }

        public BlockPos best() { return best; }

        private void column() {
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
    }
}
