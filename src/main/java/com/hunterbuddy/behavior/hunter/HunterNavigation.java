package com.hunterbuddy.behavior.hunter;

import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.util.math.BlockPos;

public final class HunterNavigation {
    private final HunterHighways highways = new HunterHighways();
    private final HunterTrailChunks chunks;

    public HunterNavigation() { this(new HunterTrailChunks()); }

    public HunterNavigation(HunterTrailChunks chunks) { this.chunks = Objects.requireNonNull(chunks); }

    public HunterSegment nearest(HunterGrid grid, HunterDimension dimension, int x, int z, double heading, HunterTuning tuning, ChunkEra era) {
        return nearest(grid, dimension, x, z, heading, tuning, era, false);
    }

    public HunterSegment nearest(HunterGrid grid, HunterDimension dimension, int x, int z, double heading, HunterTuning tuning, ChunkEra era, boolean anyHeading) {
        return grid.segmentIndex.query(x - 16, z - 16, x + 16, z + 16).stream()
            .filter(segment -> segment.era() == era && !grid.traversed.contains(segment.id())
                && !highways.follows(dimension, segment, tuning))
            .filter(segment -> anyHeading || Math.abs(Math.IEEEremainder(segment.heading() - heading, Math.PI)) < Math.toRadians(tuning.crossingAngle()))
            .filter(segment -> segment.centerline().stream().anyMatch(key -> Math.hypot(HunterCell.x(key) - x, HunterCell.z(key) - z) <= 8
                && chunks.era(grid, dimension, HunterCell.x(key), HunterCell.z(key)) == era))
            .min(Comparator.comparingDouble(segment -> segment.centerline().stream()
                .mapToDouble(key -> Math.hypot(HunterCell.x(key) - x, HunterCell.z(key) - z)).min().orElse(Double.MAX_VALUE))).orElse(null);
    }

    public HunterBand center(HunterGrid grid, HunterDimension dimension, double x, double z, double heading, int lateral, HunterTuning tuning,
                             ChunkEra era) {
        boolean modern = era == ChunkEra.MODERN_STORED;
        int radius = modern ? 16 : lateral;
        List<HunterBand> bands = new ArrayList<>();
        List<Long> band = new ArrayList<>();
        boolean leftEdge = false;
        boolean previousObserved = false;
        for (int offset = -radius; offset <= radius; offset++) {
            int cx = (int) Math.round(x - Math.sin(heading) * offset);
            int cz = (int) Math.round(z + Math.cos(heading) * offset);
            ChunkEra current = chunks.era(grid, dimension, cx, cz);
            boolean observed = current != ChunkEra.UNSEEN;
            if (current == era
                && highways.distance(dimension, cx * 16.0 + 8, cz * 16.0 + 8) > tuning.highwayTolerance()) {
                if (band.isEmpty()) leftEdge = previousObserved;
                band.add(HunterCell.key(cx, cz));
            } else if (!band.isEmpty()) {
                bands.add(new HunterBand(band.get(band.size() / 2), !modern || leftEdge && observed));
                band = new ArrayList<>();
            }
            previousObserved = observed;
        }
        if (!band.isEmpty()) bands.add(new HunterBand(band.get(band.size() / 2), !modern));
        return bands.stream().min(Comparator.comparingDouble(value ->
            Math.hypot(HunterCell.x(value.center()) - x, HunterCell.z(value.center()) - z))).orElse(null);
    }

    public long ahead(long origin, double heading, double distance) {
        return HunterCell.key((int) Math.round(HunterCell.x(origin) + Math.cos(heading) * distance),
            (int) Math.round(HunterCell.z(origin) + Math.sin(heading) * distance));
    }

    public BlockPos point(long key, int y) { return new BlockPos(HunterCell.x(key) * 16 + 8, y, HunterCell.z(key) * 16 + 8); }

    public boolean publicLeg(HunterDimension dimension, BlockPos from, BlockPos to, HunterTuning tuning) {
        if (Math.hypot(to.getX() - from.getX(), to.getZ() - from.getZ()) < 16) return false;
        int publicSamples = 0;
        for (int i = 0; i <= 16; i++) {
            if (highways.distance(dimension, from.getX() + (to.getX() - from.getX()) * i / 16.0,
                from.getZ() + (to.getZ() - from.getZ()) * i / 16.0) <= tuning.highwayTolerance()) publicSamples++;
        }
        return publicSamples / 17.0 >= tuning.highwayFollowRatio();
    }

    public HunterTrailChunks trailChunks() { return chunks; }

    void passageZones(List<HunterPassageZone> zones, Consumer<String> log) { chunks.passageZones(zones, log); }

    public HunterCellKnowledge knowledge(HunterGrid grid, HunterDimension dimension, long cell) { return chunks.knowledge(grid, dimension, cell); }

    public ChunkEra era(HunterGrid grid, HunterDimension dimension, int x, int z) { return chunks.era(grid, dimension, x, z); }

    public boolean allowed(HunterGrid grid, HunterDimension dimension, int x, int z) { return chunks.allowed(grid, dimension, x, z); }

    void noteZoneUse(HunterGrid grid, HunterDimension dimension, int x, int z) { chunks.noteZoneUse(grid, dimension, x, z); }

    public double trailDistance(HunterGrid grid, HunterDimension dimension, int x, int z, int reach) {
        return chunks.distance(grid, dimension, x, z, reach);
    }

    public boolean blocked(HunterGrid grid, HunterDimension dimension, int x, int z) {
        return era(grid, dimension, x, z) == ChunkEra.UNSEEN || !allowed(grid, dimension, x, z);
    }

    public boolean knownLine(HunterGrid grid, HunterDimension dimension, double fromX, double fromZ, long to) {
        double dx = HunterCell.x(to) + .5 - fromX;
        double dz = HunterCell.z(to) + .5 - fromZ;
        int x = (int) Math.floor(fromX);
        int z = (int) Math.floor(fromZ);
        int samples = Math.max(1, (int) Math.ceil(Math.hypot(dx, dz) * 2));
        for (int i = 1; i <= samples; i++) {
            int cx = (int) Math.floor(fromX + dx * i / samples);
            int cz = (int) Math.floor(fromZ + dz * i / samples);
            if ((cx != x || cz != z) && blocked(grid, dimension, cx, cz)) return false;
        }
        return true;
    }

    public boolean knownLine(HunterGrid grid, HunterDimension dimension, double fromX, double fromZ, long to, Long2ByteMap cells) {
        double dx = HunterCell.x(to) + .5 - fromX;
        double dz = HunterCell.z(to) + .5 - fromZ;
        int x = (int) Math.floor(fromX);
        int z = (int) Math.floor(fromZ);
        int samples = Math.max(1, (int) Math.ceil(Math.hypot(dx, dz) * 2));
        for (int i = 1; i <= samples; i++) {
            int cx = (int) Math.floor(fromX + dx * i / samples);
            int cz = (int) Math.floor(fromZ + dz * i / samples);
            if (cx == x && cz == z) continue;
            long cell = HunterCell.key(cx, cz);
            byte known = cells.get(cell);
            if (known == 0) {
                known = blocked(grid, dimension, cx, cz) ? (byte) 1 : (byte) 2;
                cells.put(cell, known);
            }
            if (known == 1) return false;
        }
        return true;
    }

    public Long modernTrail(HunterGrid grid, HunterDimension dimension, int x, int z, int radius, HunterTuning tuning, int corridor) {
        Long nearest = null;
        double best = Double.POSITIVE_INFINITY;
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
            double distance = Math.hypot(dx, dz);
            if (distance > radius || distance >= best) continue;
            if (chunks.era(grid, dimension, x + dx, z + dz) != ChunkEra.MODERN_STORED
                || highways.distance(dimension, (x + dx) * 16.0 + 8, (z + dz) * 16.0 + 8) <= corridor) continue;
            nearest = HunterCell.key(x + dx, z + dz);
            best = distance;
        }
        return nearest;
    }
}
