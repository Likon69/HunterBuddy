package com.hunterbuddy.behavior.hunter;

import java.util.Arrays;
import java.util.List;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;

public record HunterChunkSnapshot(String server, HunterDimension dimension, int session, int x, int z, int bottomY,
                                  List<ChunkSection> sections, long seenAt, HunterArrivalTracker.Estimate timing, boolean received) {
    public static HunterChunkSnapshot capture(String server, HunterDimension dimension, int session, WorldChunk chunk,
                                              HunterArrivalTracker.Estimate timing, boolean received) {
        return new HunterChunkSnapshot(server, dimension, session, chunk.getPos().x, chunk.getPos().z, chunk.getBottomY(),
            Arrays.stream(chunk.getSectionArray()).map(ChunkSection::copy).toList(), System.currentTimeMillis(), timing, received);
    }
}
