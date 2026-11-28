package com.hunterbuddy.behavior.hunter.map.atlas;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class HunterAtlasTrailCenters {
    private final Set<HunterAtlasCanvas.Segment> seen = new HashSet<>();
    private final List<HunterAtlasScene.Hit> hits = new ArrayList<>();

    void add(HunterAtlasScene.Hit hit) {
        var segment = new HunterAtlasCanvas.Segment(hit.x1(), hit.z1(), hit.x2(), hit.z2());
        boolean fresh = seen.add(segment);
        if (fresh) hits.add(hit);
    }

    List<HunterAtlasScene.Hit> snapshot() { return List.copyOf(hits); }
}
