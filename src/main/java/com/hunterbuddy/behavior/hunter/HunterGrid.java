package com.hunterbuddy.behavior.hunter;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class HunterGrid {
    public final Map<Long, HunterCell> cells = new HashMap<>();
    public final Map<String, HunterNode> nodes = new HashMap<>();
    public final Map<String, HunterSegment> segments = new HashMap<>();
    public final Set<String> traversed = new HashSet<>();
    public final Set<Long> playerTrace = new HashSet<>();
    public final Map<String, HunterFrontier> frontier = new HashMap<>();
    public final Map<String, HunterPortal> portals = new HashMap<>();
    public final Map<Long, Integer> widthSamples = new HashMap<>();
    public int measuredVd;

    public HunterCell cell(int x, int z) {
        return cells.get(HunterCell.key(x, z));
    }
}
