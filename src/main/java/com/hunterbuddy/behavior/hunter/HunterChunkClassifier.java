package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeKeys;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.IdListPalette;
import net.minecraft.world.chunk.Palette;
import net.minecraft.world.chunk.PalettedContainer;
import net.minecraft.world.chunk.WorldChunk;

public final class HunterChunkClassifier {
    private static final Set<Block> OVERWORLD_MARKERS = Set.of(Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE,
        Blocks.AMETHYST_BLOCK, Blocks.SMOOTH_BASALT, Blocks.TUFF, Blocks.KELP, Blocks.KELP_PLANT,
        Blocks.POINTED_DRIPSTONE, Blocks.DRIPSTONE_BLOCK, Blocks.DEEPSLATE, Blocks.AZALEA,
        Blocks.BIG_DRIPLEAF, Blocks.BIG_DRIPLEAF_STEM, Blocks.SMALL_DRIPLEAF, Blocks.MOSS_BLOCK,
        Blocks.CAVE_VINES, Blocks.CAVE_VINES_PLANT);
    private static final Set<Block> NETHER_MARKERS = Set.of(Blocks.ANCIENT_DEBRIS, Blocks.BLACKSTONE,
        Blocks.BASALT, Blocks.CRIMSON_NYLIUM, Blocks.WARPED_NYLIUM, Blocks.NETHER_GOLD_ORE, Blocks.IRON_CHAIN);
    private final HunterPaletteScanner scanner = new HunterPaletteScanner();

    public Observation classify(WorldChunk chunk, HunterDimension dimension, HunterCell previous, long now,
                                HunterArrivalTracker.Estimate timing, int minSections, boolean received) {
        Set<Block> markers = dimension == HunterDimension.OVERWORLD ? OVERWORLD_MARKERS : NETHER_MARKERS;
        boolean modern = false;
        boolean nonLinear = false;
        boolean ghosts = false;
        boolean readable = true;
        boolean plainsGhost = false;
        int positive = 0;
        BlockPos portal = null;
        ChunkSection[] sections = chunk.getSectionArray();
        for (int sectionIndex = 0; sectionIndex < sections.length; sectionIndex++) {
            ChunkSection section = sections[sectionIndex];
            HunterPaletteScanner.Result palette = scanner.scan(section.getBlockStateContainer(), 16);
            readable &= palette.readable();
            nonLinear |= palette.nonLinear();
            ghosts |= palette.ghosts();
            if (palette.nonLinear() || palette.ghosts()) positive++;
            if (dimension == HunterDimension.NETHER && section.getBiomeContainer() instanceof PalettedContainer<RegistryEntry<Biome>> biomes) {
                Palette<RegistryEntry<Biome>> biomePalette = biomes.data.palette();
                boolean containsPlains = !(biomePalette instanceof IdListPalette<?>)
                    && biomePalette.hasAny(entry -> entry.matchesKey(BiomeKeys.PLAINS));
                boolean usedPlains = false;
                if (containsPlains) {
                    for (int y = 0; y < 4; y++) for (int z = 0; z < 4; z++) for (int x = 0; x < 4; x++) {
                        usedPlains |= biomes.get(x, y, z).matchesKey(BiomeKeys.PLAINS);
                    }
                }
                plainsGhost |= containsPlains && !usedPlains;
            }
            if (section.isEmpty()) continue;
            int bottom = chunk.getBottomY() + sectionIndex * 16;
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                BlockState state = section.getBlockState(x, y, z);
                if ((dimension == HunterDimension.NETHER || bottom + y >= 5) && markers.contains(state.getBlock())) modern = true;
                if (portal == null && state.isOf(Blocks.NETHER_PORTAL)) {
                    portal = new BlockPos(chunk.getPos().getStartX() + x, bottom + y, chunk.getPos().getStartZ() + z);
                }
            }
        }
        PaletteState palette = plainsGhost ? PaletteState.PLAINS_GHOST
            : nonLinear && ghosts ? PaletteState.NON_LINEAR_GHOSTS : ghosts ? PaletteState.GHOSTS
            : nonLinear ? PaletteState.NON_LINEAR : readable ? PaletteState.LINEAR : PaletteState.UNKNOWN;
        boolean fresh = received && (plainsGhost || positive >= minSections);
        List<String> evidence = new ArrayList<>();
        evidence.add(modern ? "POST_112_BLOCK_PRESENT" : "NO_POST_112_BLOCK_IN_SCANNED_RANGE");
        evidence.add("PALETTE_" + palette);
        evidence.add("POSITIVE_SECTIONS=" + positive);
        ChunkEra era;
        if (!modern) era = ChunkEra.OLD_112;
        else if (!received) era = ChunkEra.UNSEEN;
        else if (!fresh && palette == PaletteState.LINEAR) era = ChunkEra.MODERN_STORED;
        else if (fresh && timing.origin() == HunterArrivalTracker.Origin.SELF_ESTIMATE) era = ChunkEra.MODERN_FRESH_MINE;
        else if (fresh && timing.origin() == HunterArrivalTracker.Origin.OTHER_ESTIMATE) era = ChunkEra.MODERN_FRESH_OTHER;
        else era = ChunkEra.UNSEEN;
        evidence.add(received ? "ARRIVAL_M_ESTIMATE=" + timing.arrival() : "BOOTSTRAP_NO_RECEIPT_TIMING");
        if (fresh) evidence.add("ORIGIN_M_ESTIMATE=" + timing.origin());
        long firstSeen = previous == null ? now : previous.firstSeenAt();
        return new Observation(new HunterCell(chunk.getPos().x, chunk.getPos().z, era, firstSeen, now, palette,
            timing.delay(), timing.arrival(), evidence), portal);
    }

    public record Observation(HunterCell cell, BlockPos activePortal) {
    }
}
