package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class HunterLineVisitStore {
    private static final Map<String, Map<HunterDimension, Set<Long>>> PLACED = new ConcurrentHashMap<>();

    private HunterLineVisitStore() {}

    public static synchronized void add(String server, HunterDimension dimension, long cell) { placed(server, dimension).add(cell); }

    public static synchronized void remove(String server, HunterDimension dimension, long cell) { placed(server, dimension).remove(cell); }

    public static synchronized List<Long> cells(String server, HunterDimension dimension) { return new ArrayList<>(placed(server, dimension)); }

    public static synchronized List<Long> take(String server, HunterDimension dimension) {
        List<Long> taken = new ArrayList<>(placed(server, dimension));
        placed(server, dimension).clear();
        return taken;
    }

    public static synchronized void clear(String server) { PLACED.remove(String.valueOf(server)); }

    private static Set<Long> placed(String server, HunterDimension dimension) {
        return PLACED.computeIfAbsent(String.valueOf(server), key -> new EnumMap<>(HunterDimension.class)).computeIfAbsent(dimension, key -> new LinkedHashSet<>());
    }
}
