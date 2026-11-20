package com.hunterbuddy.behavior.hunter.perception.chunks;

import com.hunterbuddy.behavior.hunter.route.composition.HunterArrivalTracker;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.Arrays;
import java.util.List;
import net.minecraft.world.Heightmap;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;

public record HunterChunkSnapshot(String server, HunterDimension dimension, int session, int x, int z, int bottomY, int height, long[] worldSurface,
                                  List<ChunkSection> sections, long seenAt, HunterArrivalTracker.Estimate timing, boolean received) {
    public static HunterChunkSnapshot capture(String server, HunterDimension dimension, int session, WorldChunk chunk,
                                              HunterArrivalTracker.Estimate timing, boolean received) {
        long[] surface = dimension == HunterDimension.NETHER ? chunk.getHeightmaps().stream()
            .filter(entry -> entry.getKey() == Heightmap.Type.WORLD_SURFACE).findFirst()
            .map(entry -> entry.getValue().asLongArray().clone()).orElseGet(() -> new long[0]) : new long[0];
        return new HunterChunkSnapshot(server, dimension, session, chunk.getPos().x, chunk.getPos().z, chunk.getBottomY(), chunk.getHeight(), surface,
            Arrays.stream(chunk.getSectionArray()).map(ChunkSection::copy).toList(), System.currentTimeMillis(), timing, received);
    }
}
