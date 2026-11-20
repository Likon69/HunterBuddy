package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCanvas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterHighways;
import java.util.ArrayList;
import java.util.List;

public final class HunterHighwayLines {
    private static final int BLOCKS_PER_CHUNK = 16;
    private final HunterHighways highways = new HunterHighways();
    private HunterDimension dimension;
    private HunterAtlasData.Bounds window;
    private List<HunterAtlasCanvas.Segment> lines = List.of();

    public List<HunterAtlasCanvas.Segment> within(HunterDimension next, HunterAtlasData.Bounds view) {
        boolean windowCoversView = (next == dimension && window != null && view.minX() >= window.minX() && view.minZ() >= window.minZ()
            && view.maxX() <= window.maxX() && view.maxZ() <= window.maxZ());
        if (windowCoversView) return lines;
        double width = view.maxX() - view.minX();
        double height = view.maxZ() - view.minZ();
        HunterAtlasData.Bounds wide = new HunterAtlasData.Bounds(view.minX() - width, view.minZ() - height, view.maxX() + width, view.maxZ() + height);
        List<HunterAtlasCanvas.Segment> found = new ArrayList<>();
        for (double[] line : highways.segments(next, wide.minX() * BLOCKS_PER_CHUNK, wide.minZ() * BLOCKS_PER_CHUNK,
            wide.maxX() * BLOCKS_PER_CHUNK, wide.maxZ() * BLOCKS_PER_CHUNK)) {
            found.add(new HunterAtlasCanvas.Segment(line[0] / BLOCKS_PER_CHUNK, line[1] / BLOCKS_PER_CHUNK, line[2] / BLOCKS_PER_CHUNK, line[3] / BLOCKS_PER_CHUNK));
        }
        dimension = next;
        window = wide;
        lines = List.copyOf(found);
        return lines;
    }
}
