package com.hunterbuddy.behavior.hunter.perception.chunks;

import com.hunterbuddy.behavior.hunter.route.composition.HunterArrivalTracker;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.Arrays;
import java.util.List;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;

public record HunterChunkSnapshot(String server, HunterDimension dimension, int session, int x, int z, int bottomY, int height, long[] worldSurface,
                                  List<LevelChunkSection> sections, long seenAt, HunterArrivalTracker.Estimate timing, boolean received) {
    public static HunterChunkSnapshot capture(String server, HunterDimension dimension, int session, LevelChunk chunk,
                                              HunterArrivalTracker.Estimate timing, boolean received) {
        long[] surface = dimension == HunterDimension.NETHER ? chunk.getHeightmaps().stream()
            .filter(entry -> entry.getKey() == Heightmap.Types.WORLD_SURFACE).findFirst()
            .map(entry -> entry.getValue().getRawData().clone()).orElseGet(() -> new long[0]) : new long[0];
        return new HunterChunkSnapshot(server, dimension, session, chunk.getPos().x(), chunk.getPos().z(), chunk.getMinY(), chunk.getHeight(), surface,
            Arrays.stream(chunk.getSections()).map(LevelChunkSection::copy).toList(), System.currentTimeMillis(), timing, received);
    }
}
