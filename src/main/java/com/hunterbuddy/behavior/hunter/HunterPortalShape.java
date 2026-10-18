package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.mc.WorldReader;
import net.minecraft.block.Blocks;
import net.minecraft.block.NetherPortalBlock;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public record HunterPortalShape(BlockPos base, Direction along, int width, int height, int corners) {
    public boolean contains(BlockPos pos) {
        if (pos.getY() < base.getY() || pos.getY() >= base.getY() + height) return false;
        return along == Direction.EAST ? pos.getZ() == base.getZ() && pos.getX() >= base.getX() && pos.getX() < base.getX() + width
            : pos.getX() == base.getX() && pos.getZ() >= base.getZ() && pos.getZ() < base.getZ() + width;
    }

    public static HunterPortalShape read(WorldReader world, BlockPos block) {
        if (!portal(world, block)) return null;
        Direction along = world.state(block).get(NetherPortalBlock.AXIS) == Direction.Axis.X ? Direction.EAST : Direction.SOUTH;
        BlockPos base = block.toImmutable();
        for (int i = 0; i < 21 && portal(world, base.down()); i++) base = base.down();
        for (int i = 0; i < 21 && portal(world, base.offset(along, -1)); i++) base = base.offset(along, -1);
        int width = 0, height = 0;
        while (width < 22 && portal(world, base.offset(along, width))) width++;
        while (height < 22 && portal(world, base.up(height))) height++;
        if (width < 2 || width > 21 || height < 3 || height > 21) return null;
        for (int x = 0; x < width; x++) {
            if (!obsidian(world, base.offset(along, x).down()) || !obsidian(world, base.offset(along, x).up(height))) return null;
            for (int y = 0; y < height; y++) if (!portal(world, base.offset(along, x).up(y))) return null;
        }
        for (int y = 0; y < height; y++) if (!obsidian(world, base.offset(along, -1).up(y)) || !obsidian(world, base.offset(along, width).up(y))) return null;
        int corners = 0;
        for (int x : new int[]{-1, width}) for (int y : new int[]{-1, height}) if (obsidian(world, base.offset(along, x).up(y))) corners++;
        return new HunterPortalShape(base, along, width, height, corners);
    }

    public static boolean portal(WorldReader world, BlockPos pos) { return world.inBounds(pos) && world.loaded(pos) && world.state(pos).isOf(Blocks.NETHER_PORTAL); }
    static boolean obsidian(WorldReader world, BlockPos pos) { return world.inBounds(pos) && world.loaded(pos) && world.state(pos).isOf(Blocks.OBSIDIAN); }
}
