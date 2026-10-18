package com.hunterbuddy.behavior.hunter;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

public final class HunterMemory {
    public int version = 1;
    public final Map<String, Map<HunterDimension, HunterGrid>> servers = new HashMap<>();

    public Map<HunterDimension, HunterGrid> server(String server) {
        Map<HunterDimension, HunterGrid> grids = servers.computeIfAbsent(server, ignored -> new EnumMap<>(HunterDimension.class));
        for (HunterDimension dimension : HunterDimension.values()) grids.computeIfAbsent(dimension, ignored -> new HunterGrid());
        return grids;
    }
}
