package com.hunterbuddy.behavior.farmer.logistics;

import com.hunterbuddy.behavior.farmer.zones.FarmerZone;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import com.hunterbuddy.behavior.mc.world.MineGeometry;
import com.hunterbuddy.behavior.mc.world.WorldReader;

public final class LogisticsSite {
    public static final int MAX_ATTEMPTS = 128;
    private LogisticsSite() {}
    public static boolean inside(BlockPos center, FarmerZone zone) {
        return List.of(center.offset(-2, 0, -2), center.offset(-2, 0, 2), center.offset(2, 0, -2), center.offset(2, 0, 2), center.north(3)).stream()
            .allMatch(pos -> zone.containsWithMargin(pos.getX() + 0.5, pos.getZ() + 0.5, 3));
    }

    public static boolean dry(BlockPos center, WorldReader world) {
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            BlockPos pos = center.offset(x, 0, z);
            if (!world.loaded(pos) || !world.inBounds(pos.above(2)) || !world.state(pos.below()).isCollisionShapeFullBlock(world.client().level, pos.below())
                || world.state(pos.below()).hasBlockEntity()
                || world.hardness(pos.below()) < 0
                || !world.state(pos.below()).getFluidState().isEmpty() || world.state(pos.below()).getBlock() instanceof FallingBlock)
                    return false;
            for (int y = 0; y <= 2; y++) if (!world.state(pos.above(y)).isAir()) return false;
        }
        return true;
    }

    public static BlockPos choose(WorldReader world, FarmerZone zone, int attempt) {
        BlockPos feet = world.feet();
        if (attempt == 0 && inside(feet, zone) && dry(feet, world)) return feet;
        if (attempt == 0 && world.state(feet.below()).getBlock() instanceof FallingBlock
            && MineGeometry.floor(world, feet.below()) && inside(feet.above(), zone)
            && world.inBounds(feet.above(3))) return feet.above();
        for (int radius = 0; radius <= 16; radius++) for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) {
            if (Math.max(Math.abs(x), Math.abs(z)) != radius) continue;
            BlockPos point = world.surface(feet.getX() + x, feet.getZ() + z);
            if (point == null) continue;
            boolean flat = dry(point, world);
            boolean falling = world.state(point.below()).getBlock() instanceof FallingBlock && MineGeometry.floor(world, point.below());
            if (falling) point = point.above();
            if ((flat || falling) && inside(point, zone) && world.inBounds(point.above(2)) && attempt-- <= 0) return point;
        }
        List<BlockPos> corners = zone.corners();
        int cx = (int) Math.round(corners.stream().mapToInt(BlockPos::getX).average().orElseThrow());
        int cz = (int) Math.round(corners.stream().mapToInt(BlockPos::getZ).average().orElseThrow());
        for (int radius = 0; radius <= 64; radius++) for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) {
            if (Math.max(Math.abs(x), Math.abs(z)) != radius) continue;
            BlockPos point = new BlockPos(cx + x, feet.getY(), cz + z);
            if (!inside(point, zone)) continue;
            if (attempt-- > 0) continue;
            if (world.loaded(point)) {
                int height = Math.max(world.bottomY() + 1, Math.min(world.topY() - 2,
                    world.client().level.getHeight(Heightmap.Types.MOTION_BLOCKING, point.getX(), point.getZ())));
                point = new BlockPos(point.getX(), height, point.getZ());
                if (world.hardness(point.below()) < 0 || world.state(point.below()).getBlock() instanceof FallingBlock ||
                    !world.state(point.below()).isCollisionShapeFullBlock(world.client().level, point.below())
                    && world.state(point.below()).getFluidState().isEmpty()) point = point.above();
                boolean containerFloor = false;
                for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) if (world.loaded(point.offset(dx, -1, dz)) &&
                    world.state(point.offset(dx, -1, dz)).hasBlockEntity()) containerFloor = true;
                if (containerFloor) continue;
            }
            return point;
        }
        return null;
    }

    public static List<BlockPos> shell(BlockPos center) {
        List<BlockPos> positions = new ArrayList<>();
        positions.add(center.below());
        List<BlockPos> floor = new ArrayList<>();
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) if ((x != 0 || z != 0) && !(x == 0 && (z == -1 || z == -2)))
            floor.add(center.offset(x, -1, z));
        floor.sort(Comparator.comparingInt(pos -> Math.abs(pos.getX() - center.getX()) + Math.abs(pos.getZ() - center.getZ())));
        positions.addAll(floor);
        for (int y = 0; y <= 1; y++) {
            List<BlockPos> ring = new ArrayList<>();
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++)
                if (Math.max(Math.abs(x), Math.abs(z)) == 2) ring.add(center.offset(x, y, z));
            ring.sort(Comparator.comparingInt((BlockPos pos) -> Math.abs(pos.getX() - center.getX()) + Math.abs(pos.getZ() -
                center.getZ())).reversed());
            positions.addAll(ring);
        }
        return List.copyOf(positions);
    }
}
