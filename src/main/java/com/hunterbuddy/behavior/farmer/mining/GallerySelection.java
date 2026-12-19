package com.hunterbuddy.behavior.farmer.mining;

import com.hunterbuddy.behavior.mc.world.MineGeometry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

public final class GallerySelection {
    private GallerySelection() {}

    public static boolean choose(MineSiteContext mine) {
        if (mine.facts().gallery().isEmpty()) return at(mine, BlockPos.of(mine.facts().stairs().getLast()));
        for (int index = mine.facts().gallery().size() - 1; index >= 0; index--) {
            if (at(mine, BlockPos.of(mine.facts().gallery().get(index)))) return true;
        }
        return at(mine, BlockPos.of(mine.facts().stairs().getLast()));
    }

    private static boolean at(MineSiteContext mine, BlockPos start) {
        Direction axis = StaircasePlan.toward(BlockPos.of(mine.facts().entrance()), mine.site().seed());
        int index = mine.facts().gallery().size();
        int phase = index % 28;
        int turn = phase < 12 ? 0 : phase < 14 ? 1 : phase < 26 ? 2 : 1;
        int heading = (axis.get2DDataValue() + turn) & 3;
        for (int attempt = 0; attempt < 4; attempt++) {
            BlockPos next = start.relative(Direction.from2DDataValue((heading + attempt) & 3));
            if (!mine.inside(next) || (mine.work().rejected(next) || mine.work().rejected(next.above())) || mine.facts().gallery().contains(next.asLong())
                || mine.facts().stairs().contains(next.asLong())
                || !MineGeometry.floor(mine.world(), next.below()) || !connected(mine, next)) continue;
            if (mine.facts().supports().contains(next.asLong()) || mine.facts().supports().contains(next.above().asLong())) continue;
            if (!mine.world().loaded(next.above(2)) || MineGeometry.fallingAbove(mine.world(), next.above())
                || MineGeometry.lavaAdjacent(mine.world(), next) || MineGeometry.lavaAdjacent(mine.world(), next.above())) {
                mine.work().rejectBlock(next);
                continue;
            }
            mine.access().chooseGalleryStep(start, next);
            return true;
        }
        return false;
    }

    private static boolean connected(MineSiteContext mine, BlockPos next) {
        for (BlockPos point : new BlockPos[] {next.below(), next, next.above()}) {
            if (!mine.material(point)) continue;
            if (mine.work().blocks().contains(point)) return true;
            for (Direction direction : Direction.values()) {
                if (mine.work().blocks().contains(point.relative(direction)) && mine.material(point.relative(direction))) {
                    mine.work().discoverBlock(point);
                    return true;
                }
            }
        }
        return false;
    }
}
