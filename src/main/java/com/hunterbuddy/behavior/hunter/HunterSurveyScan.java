package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.mc.WorldReader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;

public final class HunterSurveyScan {
    private static final int RADIUS = 128;
    private static final int SECTION_BLOCKS = 4096;
    private static final int READ_COST = 64;
    private static final int SEED_LIMIT = 65536;
    private static final Predicate<BlockState> RELEVANT = state -> state.isOf(Blocks.NETHER_PORTAL) || state.isOf(Blocks.OBSIDIAN);
    private final WorldReader world;
    private final BlockPos center;
    private final HunterPortalShape arrival;
    private final Consumer<HunterPortalSighting> found;
    private final List<ChunkPos> pending = new ArrayList<>();
    private final List<HunterPortalShape> litShapes = new ArrayList<>();
    private final Set<HunterFrameShape> unlitShapes = new HashSet<>();
    private final Set<Long> triedEast = new HashSet<>();
    private final Set<Long> triedSouth = new HashSet<>();
    private final int total;
    private ChunkSection[] sections = new ChunkSection[0];
    private ChunkSection active;
    private int chunkX;
    private int chunkZ;
    private int bottomY;
    private int activeBottomY;
    private int section;
    private int cursor;

    public HunterSurveyScan(WorldReader world, BlockPos center, HunterPortalShape arrival, int viewDistance, Consumer<HunterPortalSighting> found) {
        this.world = world;
        this.center = center;
        this.arrival = arrival;
        this.found = found;
        BlockPos feet = world.feet();
        for (int x = (center.getX() - RADIUS) >> 4; x <= (center.getX() + RADIUS) >> 4; x++) {
            for (int z = (center.getZ() - RADIUS) >> 4; z <= (center.getZ() + RADIUS) >> 4; z++) {
                if (Math.max(Math.abs(x - (feet.getX() >> 4)), Math.abs(z - (feet.getZ() >> 4))) <= viewDistance) pending.add(new ChunkPos(x, z));
            }
        }
        pending.sort(Comparator.comparingDouble(pos -> Math.hypot(pos.x * 16 + 8 - center.getX(), pos.z * 16 + 8 - center.getZ())));
        total = pending.size();
    }

    public boolean step(int budget) {
        while (budget > 0 && world.available()) {
            if (active != null) budget = blocks(budget);
            else if (section < sections.length) budget = probe(budget);
            else if (!next()) break;
        }
        return pending.isEmpty() && active == null && section >= sections.length;
    }

    public int scanned() { return total - pending.size(); }

    public int total() { return total; }

    private boolean next() {
        for (Iterator<ChunkPos> iterator = pending.iterator(); iterator.hasNext(); ) {
            ChunkPos pos = iterator.next();
            WorldChunk chunk = world.client().world.getChunkManager().getWorldChunk(pos.x, pos.z);
            if (chunk == null) continue;
            iterator.remove();
            sections = chunk.getSectionArray();
            bottomY = chunk.getBottomY();
            chunkX = pos.x;
            chunkZ = pos.z;
            section = 0;
            return true;
        }
        return false;
    }

    private int probe(int budget) {
        ChunkSection candidate = sections[section];
        int bottom = bottomY + section * 16;
        section++;
        if (!candidate.hasAny(RELEVANT)) return budget - 1;
        active = candidate;
        activeBottomY = bottom;
        cursor = 0;
        return budget - 1;
    }

    private int blocks(int budget) {
        while (budget > 0 && cursor < SECTION_BLOCKS) {
            int index = cursor++;
            budget--;
            BlockState state = active.getBlockState(index & 15, index >> 8, index >> 4 & 15);
            boolean portal = state.isOf(Blocks.NETHER_PORTAL);
            if (!portal && !state.isOf(Blocks.OBSIDIAN)) continue;
            BlockPos pos = new BlockPos(chunkX * 16 + (index & 15), activeBottomY + (index >> 8), chunkZ * 16 + (index >> 4 & 15));
            if (Math.abs(pos.getX() - center.getX()) > RADIUS || Math.abs(pos.getZ() - center.getZ()) > RADIUS) continue;
            budget -= portal ? lit(pos) : unlit(pos);
        }
        if (cursor >= SECTION_BLOCKS) active = null;
        return budget;
    }

    private int lit(BlockPos pos) {
        if (arrival.contains(pos) || litShapes.stream().anyMatch(shape -> shape.contains(pos))) return 0;
        HunterPortalShape shape = HunterPortalShape.read(world, pos);
        if (shape == null) return READ_COST;
        litShapes.add(shape);
        found.accept(new HunterPortalSighting(HunterCheckPoint.at(shape.base()), true, shape.corners()));
        return READ_COST;
    }

    private int unlit(BlockPos pos) {
        int cost = 0;
        for (Direction along : new Direction[] {Direction.EAST, Direction.SOUTH}) {
            Set<Long> tried = along == Direction.EAST ? triedEast : triedSouth;
            for (BlockPos seed : new BlockPos[] {pos.offset(along), pos.offset(along.getOpposite()), pos.up(), pos.down()}) {
                if (tried.size() >= SEED_LIMIT || !tried.add(seed.asLong())) continue;
                cost += READ_COST;
                HunterFrameShape frame = HunterFrameShape.read(world, seed, along);
                if (frame != null && unlitShapes.add(frame)) found.accept(new HunterPortalSighting(HunterCheckPoint.at(frame.base()), false, frame.corners()));
            }
        }
        return cost;
    }
}
