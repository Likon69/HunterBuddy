package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.List;

public final class HunterNode {
    public final String id;
    public final HunterDimension dimension;
    public final int chunkX;
    public final int chunkZ;
    public final Kind kind;
    public final Square square;
    public final int side;
    public final ChunkEra era;
    public List<String> segments;
    public final long firstSeenAt;
    public long seenAt;
    public double score;
    public List<String> reasons = new ArrayList<>();
    public HunterShadow shadow;
    public String decision = "OBSERVE";
    public String announced = "";

    public HunterNode(HunterDimension dimension, int chunkX, int chunkZ, Kind kind, Square square,
                      int side, ChunkEra era, List<String> segments, long now) {
        this.dimension = dimension;
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.kind = kind;
        this.square = square;
        this.side = side;
        this.era = era;
        this.segments = List.copyOf(segments);
        firstSeenAt = now;
        seenAt = now;
        id = kind + ":" + square + ":" + side + ":" + chunkX + ":" + chunkZ;
    }

    public double x() {
        return chunkX * 16.0 + 8;
    }

    public double z() {
        return chunkZ * 16.0 + 8;
    }

    public enum Kind { FORK, CROSSING, END, SQUARE, HUB }
    public enum Square { NONE, SQUARE_PORTAL_112, SQUARE_SPAWN, SQUARE_PORTAL_MODERN }
}
