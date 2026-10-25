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
    public double isolation;
    public int knownPerimeter;
    public int squareMinX;
    public int squareMinZ;
    public int slack;
    public boolean measured;
    public HunterArrival arrival;
    public boolean noPlayerTrace;
    public boolean inspected;
    public boolean late;
    public boolean confirmedEnd;
    public Skip skip;
    public transient long evaluatedAt;
    public transient double crossingRatio;
    transient HunterStopWidth stopWidth;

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

    public String decisionSignature() {
        return decision + ":" + score + ":" + reasons.stream().filter(reason -> reason.startsWith("SIGNAL_"))
            .map(reason -> reason.split(" ", 2)[0]).distinct().sorted().toList();
    }

    public HunterNode snapshot() {
        HunterNode copy = new HunterNode(dimension, chunkX, chunkZ, kind, square, side, era, segments, firstSeenAt);
        copy.seenAt = seenAt;
        copy.score = score;
        copy.reasons = List.copyOf(reasons);
        copy.stopWidth = stopWidth;
        copy.shadow = shadow;
        copy.decision = decision;
        copy.announced = announced;
        copy.isolation = isolation;
        copy.knownPerimeter = knownPerimeter;
        copy.squareMinX = squareMinX;
        copy.squareMinZ = squareMinZ;
        copy.slack = slack;
        copy.measured = measured;
        copy.arrival = arrival;
        copy.noPlayerTrace = noPlayerTrace;
        copy.inspected = inspected;
        copy.late = late;
        copy.confirmedEnd = confirmedEnd;
        copy.skip = skip;
        copy.crossingRatio = crossingRatio;
        return copy;
    }

    public enum Kind { FORK, CROSSING, END, SQUARE, HUB, STOP }
    public enum Square { NONE, SQUARE_PORTAL_112, SQUARE_PORTAL_MODERN, SQUARE_PASSAGE_MODERN, SEEN_PORTAL, OWN_PORTAL, SIGNAL_MOTIF }
    public enum Skip { EXPLORED, FAILED }
}
