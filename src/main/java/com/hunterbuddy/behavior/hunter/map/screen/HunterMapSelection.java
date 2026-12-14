package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineVisitStore;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

public final class HunterMapSelection {
    private static final Map<String, List<String>> SELECTED = new HashMap<>();
    private static final Map<String, Map<String, Double>> LENGTHS = new HashMap<>();
    private HunterMapSelection() {}
    public static List<String> get(String server, HunterDimension dimension) { return SELECTED.getOrDefault(server + "|" + dimension, List.of()); }
    public static void clear(String server) {
        HunterLineVisitStore.clear(server);
        for (HunterDimension dimension : HunterDimension.values()) set(server, dimension, List.of(), Map.of());
    }

    public static Map<HunterDimension, Map<String, Double>> snapshot(String server) {
        Map<HunterDimension, Map<String, Double>> saved = new EnumMap<>(HunterDimension.class);
        for (HunterDimension dimension : HunterDimension.values()) {
            if (get(server, dimension).isEmpty()) continue;
            Map<String, Double> lengths = new LinkedHashMap<>();
            for (String id : get(server, dimension)) lengths.put(id, lengths(server, dimension).getOrDefault(id, 0.0));
            saved.put(dimension, lengths);
        }
        return saved;
    }

    public static void restore(String server, Map<HunterDimension, Map<String, Double>> saved) {
        saved.forEach((dimension, lengths) -> { if (dimension == HunterDimension.NETHER && get(server, dimension).isEmpty()) set(server, dimension, List.copyOf(lengths.keySet()), lengths); });
    }

    static Map<String, Double> lengths(String server, HunterDimension dimension) { return LENGTHS.getOrDefault(server + "|" + dimension, Map.of()); }
    static void set(String server, HunterDimension dimension, List<String> ids, Map<String, Double> lengths) {
        List<String> selected = List.copyOf(new LinkedHashSet<>(ids));
        if (selected.size() > 1) selected = HunterAtlasMaps.atlas(server, dimension).distinctSelection(selected);
        Map<String, Double> kept = new LinkedHashMap<>();
        for (String id : selected) if (lengths.containsKey(id)) kept.put(id, lengths.get(id));
        SELECTED.put(server + "|" + dimension, selected);
        LENGTHS.put(server + "|" + dimension, Map.copyOf(kept));
        HunterMapVeil.instance().select(server, dimension, selected);
    }
}
