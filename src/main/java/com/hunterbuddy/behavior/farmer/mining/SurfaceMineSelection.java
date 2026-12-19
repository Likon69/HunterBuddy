package com.hunterbuddy.behavior.farmer.mining;

import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import com.hunterbuddy.behavior.mc.world.MineGeometry;

public final class SurfaceMineSelection {
    private SurfaceMineSelection() {}

    public static boolean choose(MineSiteContext mine) {
        mine.work().discardBlocks(point -> mine.world().loaded(point) && !mine.material(point));
        List<BlockPos> points = mine.work().blocks().stream().filter(mine::material)
            .filter(point -> !mine.facts().supports().contains(point.asLong()))
            .sorted(Comparator.<BlockPos>comparingInt(BlockPos::getY).reversed()
                .thenComparingDouble(point -> point.distSqr(mine.world().feet()))).toList();
        if (points.isEmpty()) return false;
        for (BlockPos point : points) {
            if (mine.work().rejected(point)) continue;
            if (!MineGeometry.clear(mine.world(), point.above()) || MineGeometry.fallingAbove(mine.world(), point)
                || !MineGeometry.floor(mine.world(), point.below())) continue;
            BlockPos stand = stand(mine, point);
            if (stand == null) continue;
            mine.chooseSurfaceBlock(point, stand);
            return true;
        }
        return false;
    }

    private static BlockPos stand(MineSiteContext mine, BlockPos point) {
        BlockPos anchor = BlockPos.of(mine.facts().stairs().getLast());
        BlockPos best = null;
        double distance = Double.POSITIVE_INFINITY;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            for (int height = 0; height <= 1; height++) {
                BlockPos feet = point.relative(direction).above(height);
                if (!mine.inside(feet) || !MineGeometry.standing(mine.world(), feet)) continue;
                if (feet.getY() < anchor.getY() && (feet.getY() != anchor.getY() - 1
                    || Math.abs(feet.getX() - anchor.getX()) + Math.abs(feet.getZ() - anchor.getZ()) != 1)) continue;
                double score = feet.distSqr(mine.world().feet());
                if (score < distance) {
                    distance = score;
                    best = feet;
                }
            }
        }
        return best;
    }
}
