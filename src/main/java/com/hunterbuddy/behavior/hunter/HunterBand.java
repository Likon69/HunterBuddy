package com.hunterbuddy.behavior.hunter;

public record HunterBand(long center, boolean twoEdges) {
    public long target(long projected) { return twoEdges ? center : projected; }
}
