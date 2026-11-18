package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.List;

final class HunterHighwayLines {
    private static final int BLOCKS_PER_CHUNK = 16;
    private final HunterHighways highways = new HunterHighways();
    private HunterDimension dimension;
    private HunterAtlasData.Bounds bounds;
    private List<HunterAtlasCanvas.Segment> lines = List.of();

    List<HunterAtlasCanvas.Segment> within(HunterDimension next, HunterAtlasData.Bounds view) {
        if (next == dimension && view.equals(bounds)) return lines;
        List<HunterAtlasCanvas.Segment> found = new ArrayList<>();
        for (double[] line : highways.segments(next, view.minX() * BLOCKS_PER_CHUNK, view.minZ() * BLOCKS_PER_CHUNK,
            view.maxX() * BLOCKS_PER_CHUNK, view.maxZ() * BLOCKS_PER_CHUNK)) {
            found.add(new HunterAtlasCanvas.Segment(line[0] / BLOCKS_PER_CHUNK, line[1] / BLOCKS_PER_CHUNK, line[2] / BLOCKS_PER_CHUNK, line[3] / BLOCKS_PER_CHUNK));
        }
        dimension = next;
        bounds = view;
        lines = List.copyOf(found);
        return lines;
    }
}
