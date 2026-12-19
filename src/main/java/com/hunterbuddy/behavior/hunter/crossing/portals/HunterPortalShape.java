package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.mc.world.WorldReader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;

public record HunterPortalShape(BlockPos base, Direction along, int width, int height, int corners, int upperCorners) {
    public boolean hunterFrame() { return corners == 0 || corners == 2 && upperCorners == 2; }

    public boolean contains(BlockPos pos) {
        if (pos.getY() < base.getY() || pos.getY() >= base.getY() + height) return false;
        return along == Direction.EAST ? pos.getZ() == base.getZ() && pos.getX() >= base.getX() && pos.getX() < base.getX() + width
            : pos.getX() == base.getX() && pos.getZ() >= base.getZ() && pos.getZ() < base.getZ() + width;
    }

    public static HunterPortalShape read(WorldReader world, BlockPos block) {
        if (!portal(world, block)) return null;
        Direction along = world.state(block).getValue(NetherPortalBlock.AXIS) == Direction.Axis.X ? Direction.EAST : Direction.SOUTH;
        BlockPos base = block.immutable();
        for (int i = 0; i < 21 && portal(world, base.below()); i++) base = base.below();
        for (int i = 0; i < 21 && portal(world, base.relative(along, -1)); i++) base = base.relative(along, -1);
        int width = 0, height = 0;
        while (width < 22 && portal(world, base.relative(along, width))) width++;
        while (height < 22 && portal(world, base.above(height))) height++;
        if (width < 2 || width > 21 || height < 3 || height > 21) return null;
        for (int x = 0; x < width; x++) {
            if (!obsidian(world, base.relative(along, x).below()) || !obsidian(world, base.relative(along, x).above(height))) return null;
            for (int y = 0; y < height; y++) if (!portal(world, base.relative(along, x).above(y))) return null;
        }
        for (int y = 0; y < height; y++) if (!obsidian(world, base.relative(along, -1).above(y)) || !obsidian(world, base.relative(along, width).above(y))) return null;
        int corners = 0, upperCorners = 0;
        for (int x : new int[]{-1, width}) for (int y : new int[]{-1, height}) if (obsidian(world, base.relative(along, x).above(y))) {
            corners++;
            if (y == height) upperCorners++;
        }
        return new HunterPortalShape(base, along, width, height, corners, upperCorners);
    }

    public static HunterPortalShape nearby(WorldReader world, BlockPos point) {
        HunterPortalShape portal = read(world, point);
        for (int x = -3; portal == null && x <= 3; x++) for (int y = -2; portal == null && y <= 2; y++) for (int z = -3; portal == null && z <= 3; z++) {
            portal = read(world, point.offset(x, y, z));
        }
        return portal;
    }

    public static boolean portal(WorldReader world, BlockPos pos) { return world.inBounds(pos) && world.loaded(pos) && world.state(pos).is(Blocks.NETHER_PORTAL); }
    public static boolean obsidian(WorldReader world, BlockPos pos) { return world.inBounds(pos) && world.loaded(pos) && world.state(pos).is(Blocks.OBSIDIAN); }
}
