package com.hunterbuddy.behavior.hunter.perception.chunks;

import com.hunterbuddy.behavior.hunter.journal.trace.HunterMeasurements;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterBlockSignals;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.route.composition.HunterArrivalTracker;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterBedrock112;
import java.util.List;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.FireBlock;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeKeys;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.IdListPalette;
import net.minecraft.world.chunk.PalettedContainer;

public final class HunterChunkClassifier {
    private static final Set<Block> OVERWORLD_MARKERS = Set.of(Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE,
        Blocks.AMETHYST_BLOCK, Blocks.SMOOTH_BASALT, Blocks.TUFF, Blocks.KELP, Blocks.KELP_PLANT,
        Blocks.POINTED_DRIPSTONE, Blocks.DRIPSTONE_BLOCK, Blocks.DEEPSLATE, Blocks.AZALEA,
        Blocks.BIG_DRIPLEAF, Blocks.BIG_DRIPLEAF_STEM, Blocks.SMALL_DRIPLEAF, Blocks.MOSS_BLOCK,
        Blocks.CAVE_VINES, Blocks.CAVE_VINES_PLANT);
    private static final Set<Block> NETHER_MARKERS = Set.of(Blocks.ANCIENT_DEBRIS, Blocks.BLACKSTONE,
        Blocks.BASALT, Blocks.CRIMSON_NYLIUM, Blocks.WARPED_NYLIUM, Blocks.NETHER_GOLD_ORE, Blocks.IRON_CHAIN);
    private final HunterPaletteScanner scanner = new HunterPaletteScanner();

    public Observation classify(HunterChunkSnapshot chunk, int minSections) {
        long started = System.nanoTime();
        BiomeEvidence biomes = readBiomes(chunk);
        BlockEvidence blocks = readBlocks(chunk, biomes.modern());
        PaletteEvidence evidence = readPalettes(chunk, minSections);
        PaletteState palette = paletteState(biomes.plains(), evidence);
        boolean conversion = evidence.positive() >= minSections;
        boolean fresh = chunk.received() && (biomes.plains() || conversion);
        ChunkEra era = classifyEra(blocks.modern(), fresh, chunk, palette);
        int flags = HunterCell.FIRST_RECEIPT | (biomes.modern() ? HunterCell.MODERN_BIOME : 0)
            | (biomes.plains() ? HunterCell.PLAINS_BIOME : 0);
        if (era == ChunkEra.OLD_112 && conversion) {
            flags |= HunterCell.VIRGIN;
            if (chunk.received() && chunk.timing().arrival() == HunterCell.Arrival.MEM) flags |= HunterCell.OLD_FIRST_LOAD_OTHER;
        }
        HunterBedrock112.Result bedrock = chunk.dimension() == HunterDimension.NETHER
            ? new HunterBedrock112().compare(chunk.x(), chunk.z(), key -> state(chunk, key & 15, key >>> 8, key >>> 4 & 15).isOf(Blocks.BEDROCK))
            : new HunterBedrock112.Result(0, 0);
        HunterCell cell = new HunterCell(chunk.x(), chunk.z(), era, chunk.seenAt(), chunk.seenAt(), palette,
            (int) Math.min(Integer.MAX_VALUE, chunk.timing().delay()), chunk.timing().arrival(), flags);
        List<HunterSignal> signals = new HunterBlockSignals().scan(chunk, era);
        return new Observation(chunk.server(), chunk.dimension(), chunk.session(), cell, blocks.portal(), chunk.received(),
            new HunterMeasurements.Sample(bedrock.matches(), bedrock.compared(), blocks.fires(), System.nanoTime() - started), signals);
    }



    private boolean agedFire(BlockState state) {
        return state.isOf(Blocks.FIRE) && state.get(FireBlock.AGE) > 0;
    }

    private BlockState state(HunterChunkSnapshot chunk, int x, int y, int z) {
        int index = Math.floorDiv(y - chunk.bottomY(), 16);
        return index < 0 || index >= chunk.sections().size() ? Blocks.AIR.getDefaultState()
            : chunk.sections().get(index).getBlockState(x, Math.floorMod(y, 16), z);
    }

    public record Observation(String server, HunterDimension dimension, int session, HunterCell cell, BlockPos activePortal,
                              boolean received, HunterMeasurements.Sample measurement, List<HunterSignal> signals) {}

    private record BiomeEvidence(boolean modern, boolean plains) {}
    private record BlockEvidence(boolean modern, BlockPos portal, int fires) {}
    private record PaletteEvidence(boolean readable, boolean nonLinear, boolean ghosts, int positive) {}

    private BiomeEvidence readBiomes(HunterChunkSnapshot chunk) {
        boolean modernBiome = false;
        boolean plains = false;
        if (chunk.dimension() == HunterDimension.NETHER) for (ChunkSection section : chunk.sections()) {
            if (section.getBiomeContainer() instanceof PalettedContainer<RegistryEntry<Biome>> biomes
                && !(biomes.data.palette() instanceof IdListPalette<?>)) {
                plains |= biomes.data.palette().hasAny(entry -> entry.matchesKey(BiomeKeys.PLAINS));
                modernBiome |= biomes.data.palette().hasAny(entry -> !entry.matchesKey(BiomeKeys.NETHER_WASTES));
            } else for (int y = 0; y < 4; y++) for (int z = 0; z < 4; z++) for (int x = 0; x < 4; x++) {
                RegistryEntry<Biome> biome = section.getBiome(x, y, z);
                plains |= biome.matchesKey(BiomeKeys.PLAINS);
                modernBiome |= !biome.matchesKey(BiomeKeys.NETHER_WASTES);
            }
        }
        return new BiomeEvidence(modernBiome, plains);
    }

    private BlockEvidence readBlocks(HunterChunkSnapshot chunk, boolean modernBiome) {
        Set<Block> markers = chunk.dimension() == HunterDimension.NETHER ? NETHER_MARKERS : OVERWORLD_MARKERS;
        boolean modern = modernBiome;
        BlockPos portal = null;
        int fires = 0;
        for (int index = 0; index < chunk.sections().size(); index++) {
            ChunkSection section = chunk.sections().get(index);
            if (section.isEmpty()) continue;
            int bottom = chunk.bottomY() + index * 16;
            boolean marker = !modern && bottom + 15 >= 5 && section.hasAny(state -> markers.contains(state.getBlock()));
            boolean portalCandidate = portal == null && section.hasAny(state -> state.isOf(Blocks.NETHER_PORTAL));
            boolean fireCandidate = chunk.dimension() == HunterDimension.NETHER && section.hasAny(this::agedFire);
            if (!marker && !portalCandidate && !fireCandidate) continue;
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                BlockState state = section.getBlockState(x, y, z);
                if (marker && bottom + y >= 5 && markers.contains(state.getBlock())) modern = true;
                if (portalCandidate && portal == null && state.isOf(Blocks.NETHER_PORTAL)) {
                    portal = new BlockPos(chunk.x() * 16 + x, bottom + y, chunk.z() * 16 + z);
                }
                if (fireCandidate && agedFire(state) && state(chunk, x, bottom + y - 1, z).isOf(Blocks.NETHERRACK)) fires++;
            }
        }
        return new BlockEvidence(modern, portal, fires);
    }

    private PaletteEvidence readPalettes(HunterChunkSnapshot chunk, int minSections) {
        boolean readable = false;
        boolean nonLinear = false;
        boolean ghosts = false;
        int positive = 0;
        for (ChunkSection section : chunk.sections()) {
            HunterPaletteScanner.Result result = scanner.scan(section.getBlockStateContainer());
            readable |= result.readable();
            nonLinear |= result.nonLinear();
            ghosts |= result.ghosts();
            if ((result.nonLinear() || result.ghosts()) && ++positive >= minSections) break;
        }
        return new PaletteEvidence(readable, nonLinear, ghosts, positive);
    }

    private PaletteState paletteState(boolean plains, PaletteEvidence evidence) {
        if (plains) return PaletteState.PLAINS_GHOST;
        if (evidence.nonLinear() && evidence.ghosts()) return PaletteState.NON_LINEAR_GHOSTS;
        if (evidence.ghosts()) return PaletteState.GHOSTS;
        if (evidence.nonLinear()) return PaletteState.NON_LINEAR;
        if (evidence.readable()) return PaletteState.LINEAR;
        return PaletteState.UNKNOWN;
    }

    private ChunkEra classifyEra(boolean modern, boolean fresh, HunterChunkSnapshot chunk, PaletteState palette) {
        if (!modern) return ChunkEra.OLD_112;
        if (fresh && chunk.timing().origin() == HunterArrivalTracker.Origin.SELF_ESTIMATE) return ChunkEra.MODERN_FRESH_MINE;
        if (fresh && chunk.timing().origin() == HunterArrivalTracker.Origin.OTHER_ESTIMATE) return ChunkEra.MODERN_FRESH_OTHER;
        if (!fresh && palette == PaletteState.LINEAR) return ChunkEra.MODERN_STORED;
        return ChunkEra.MODERN_UNCERTAIN;
    }

}
