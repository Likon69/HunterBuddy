package com.hunterbuddy.behavior.hunter.perception.signals;

import com.hunterbuddy.behavior.hunter.perception.chunks.HunterChunkSnapshot;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

public final class HunterBlockSignals {
    private static final Set<Block> NATURAL_112 = Set.of(Blocks.NETHERRACK, Blocks.BEDROCK, Blocks.LAVA, Blocks.SOUL_SAND,
        Blocks.GRAVEL, Blocks.GLOWSTONE, Blocks.FIRE, Blocks.BROWN_MUSHROOM, Blocks.RED_MUSHROOM, Blocks.NETHER_QUARTZ_ORE,
        Blocks.MAGMA_BLOCK, Blocks.NETHER_BRICKS, Blocks.NETHER_BRICK_FENCE, Blocks.NETHER_BRICK_STAIRS,
        Blocks.NETHER_WART, Blocks.SPAWNER, Blocks.CHEST);

    public List<HunterSignal> scan(HunterChunkSnapshot chunk, ChunkEra era) {
        if (chunk.dimension() == HunterDimension.OVERWORLD) return overworld(chunk, era);
        List<HunterSignal> signals = new ArrayList<>();
        signals.addAll(new HunterRoofSignals().scan(chunk, era));
        HunterSignalAccumulator blocks = new HunterSignalAccumulator(chunk.seenAt(), era);
        boolean strict = chunk.dimension() == HunterDimension.NETHER && era == ChunkEra.OLD_112;
        boolean ruined = strict && contains(chunk, Blocks.CRYING_OBSIDIAN);
        for (int index = chunk.sections().size() - 1; index >= 0; index--) {
            LevelChunkSection section = chunk.sections().get(index);
            if (section.hasOnlyAir()) continue;
            int bottom = chunk.bottomY() + index * 16;
            boolean player = strict && section.maybeHas(state -> player(state, ruined));
            boolean marked = !strict && section.maybeHas(HunterBlockSignals::neverNatural);
            boolean fire = section.maybeHas(state -> state.is(Blocks.FIRE));
            boolean rotated = chunk.dimension() == HunterDimension.NETHER && section.maybeHas(HunterRotatedBasalt::of);
            if (!player && !marked && !fire && !rotated) continue;
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                BlockState state = section.getBlockState(x, y, z);
                if (player && player(state, ruined)) blocks.add(kind(state), chunk.x() * 16 + x, bottom + y, chunk.z() * 16 + z);
                if (marked && neverNatural(state)) blocks.add(kind(state), chunk.x() * 16 + x, bottom + y, chunk.z() * 16 + z);
                if (rotated && HunterRotatedBasalt.of(state)) blocks.add(HunterSignal.Kind.ROTATED_BASALT, chunk.x() * 16 + x, bottom + y, chunk.z() * 16 + z);
                if (fire && state.is(Blocks.FIRE)) {
                    BlockState base = state(chunk, x, bottom + y - 1, z);
                    if (!base.is(Blocks.NETHERRACK) && !base.is(Blocks.MAGMA_BLOCK)) {
                        blocks.add(HunterSignal.Kind.FIRE, chunk.x() * 16 + x, bottom + y, chunk.z() * 16 + z);
                    }
                }
            }
        }
        signals.addAll(blocks.signals());
        return List.copyOf(signals);
    }

    private List<HunterSignal> overworld(HunterChunkSnapshot chunk, ChunkEra era) {
        HunterSignalAccumulator blocks = new HunterSignalAccumulator(chunk.seenAt(), era);
        boolean chests = groupedChests(chunk);
        for (int index = 0; index < chunk.sections().size(); index++) {
            LevelChunkSection section = chunk.sections().get(index);
            if (section.hasOnlyAir() || !section.maybeHas(state -> overworldKind(state, era, chests) != null)) continue;
            int bottom = chunk.bottomY() + index * 16;
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                HunterSignal.Kind kind = overworldKind(section.getBlockState(x, y, z), era, chests);
                if (kind == HunterSignal.Kind.OVERWORLD_FIRE) {
                    BlockState base = state(chunk, x, bottom + y - 1, z);
                    if (base.is(Blocks.NETHERRACK) || base.is(Blocks.MAGMA_BLOCK)) continue;
                }
                if (kind != null) blocks.add(kind, chunk.x() * 16 + x, bottom + y, chunk.z() * 16 + z);
            }
        }
        return blocks.signals();
    }

    private HunterSignal.Kind overworldKind(BlockState state, ChunkEra era, boolean chests) {
        if (state.is(Blocks.FIRE)) return HunterSignal.Kind.OVERWORLD_FIRE;
        if (state.getBlock() instanceof ShulkerBoxBlock) return HunterSignal.Kind.SHULKER;
        if (state.is(Blocks.ENDER_CHEST) || chests && chest(state)) return HunterSignal.Kind.CHEST;
        if (era == ChunkEra.OLD_112 && state.getBlock() instanceof BedBlock) return HunterSignal.Kind.BED;
        return null;
    }

    private boolean groupedChests(HunterChunkSnapshot chunk) {
        int count = 0;
        for (LevelChunkSection section : chunk.sections()) {
            if (!section.maybeHas(this::chest)) continue;
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                if (chest(section.getBlockState(x, y, z)) && ++count >= 2) return true;
            }
        }
        return false;
    }

    private boolean chest(BlockState state) { return state.is(Blocks.CHEST) || state.is(Blocks.TRAPPED_CHEST); }

    private boolean player(BlockState state, boolean ruined) {
        if (state.isAir() || NATURAL_112.contains(state.getBlock())) return false;
        return !ruined || !state.is(Blocks.OBSIDIAN) && !state.is(Blocks.GOLD_BLOCK) && !state.is(Blocks.CRYING_OBSIDIAN);
    }

    private static boolean neverNatural(BlockState state) {
        Block block = state.getBlock();
        return block instanceof ShulkerBoxBlock || block instanceof BedBlock || block instanceof SignBlock
            || state.is(Blocks.TRAPPED_CHEST) || state.is(Blocks.ENDER_CHEST);
    }

    private HunterSignal.Kind kind(BlockState state) {
        if (state.getBlock() instanceof ShulkerBoxBlock) return HunterSignal.Kind.SHULKER;
        if (state.getBlock() instanceof BedBlock) return HunterSignal.Kind.BED;
        if (state.getBlock() instanceof SignBlock) return HunterSignal.Kind.SIGN;
        if (state.is(Blocks.TRAPPED_CHEST) || state.is(Blocks.ENDER_CHEST)) return HunterSignal.Kind.CHEST;
        if (state.is(Blocks.OBSIDIAN)) return HunterSignal.Kind.OBSIDIAN;
        return HunterSignal.Kind.PLAYER_BLOCK;
    }

    private boolean contains(HunterChunkSnapshot chunk, Block block) {
        for (LevelChunkSection section : chunk.sections()) {
            if (!section.maybeHas(state -> state.is(block))) continue;
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                if (section.getBlockState(x, y, z).is(block)) return true;
            }
        }
        return false;
    }

    private BlockState state(HunterChunkSnapshot chunk, int x, int y, int z) {
        int index = Math.floorDiv(y - chunk.bottomY(), 16);
        return index < 0 || index >= chunk.sections().size() ? Blocks.AIR.defaultBlockState()
            : chunk.sections().get(index).getBlockState(x, Math.floorMod(y, 16), z);
    }

}
