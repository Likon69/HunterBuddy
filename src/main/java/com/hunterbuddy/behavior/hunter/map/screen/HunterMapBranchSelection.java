package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class HunterMapBranchSelection {
    private final Set<String> selected = new LinkedHashSet<>();
    private final Map<String, Double> selectedLengths = new HashMap<>();
    private final Map<HunterDimension, Set<String>> keptSelected = new EnumMap<>(HunterDimension.class);
    private final Map<HunterDimension, Map<String, Double>> keptLengths = new EnumMap<>(HunterDimension.class);

    Set<String> ids() { return Collections.unmodifiableSet(selected); }
    Map<String, Double> lengths() { return Collections.unmodifiableMap(selectedLengths); }

    void restore(String server, HunterDimension dimension) {
        selected.addAll(HunterMapSelection.get(server, dimension));
        selectedLengths.putAll(HunterMapSelection.lengths(server, dimension));
    }

    void clear() { selected.clear(); selectedLengths.clear(); }

    void clearAll() {
        clear();
        keptSelected.clear();
        keptLengths.clear();
    }

    Set<String> selected(HunterDimension shown, HunterDimension dimension, String server) {
        return new LinkedHashSet<>(shown == dimension ? selected : keptSelected.getOrDefault(dimension, new LinkedHashSet<>(HunterMapSelection.get(server, dimension))));
    }

    void acceptSelection(HunterDimension shown, HunterDimension dimension, List<String> ids, Map<String, Double> lengths) {
        if (shown == dimension) {
            selected.clear();
            selected.addAll(ids);
            selectedLengths.clear();
            selectedLengths.putAll(lengths);
        } else {
            keptSelected.put(dimension, new LinkedHashSet<>(ids));
            keptLengths.put(dimension, new HashMap<>(lengths));
        }
    }

    void rememberDimension(HunterDimension dimension) {
        keptSelected.put(dimension, new LinkedHashSet<>(selected));
        keptLengths.put(dimension, new HashMap<>(selectedLengths));
    }

    void restoreDimension(String server, HunterDimension dimension) {
        selected.clear();
        selectedLengths.clear();
        selected.addAll(keptSelected.getOrDefault(dimension, new LinkedHashSet<>(HunterMapSelection.get(server, dimension))));
        selectedLengths.putAll(keptLengths.getOrDefault(dimension, HunterMapSelection.lengths(server, dimension)));
    }

    void chooseLine(HunterAtlasData.Line line, boolean toggle, String server, HunterDimension dimension) {
        if (line == null && toggle) return;
        if (!toggle || line == null) {
            selected.clear();
            selectedLengths.clear();
        }
        if (line == null) { HunterMapSelection.set(server, dimension, List.of(), Map.of()); return; }
        if (toggle && selected.remove(line.id())) selectedLengths.remove(line.id());
        else add(line);
        publish(server, dimension);
    }

    void chooseLines(Collection<HunterAtlasData.Line> lines, boolean add, String server, HunterDimension dimension) {
        if (lines.isEmpty()) return;
        if (!add) clear();
        lines.forEach(this::add);
        publish(server, dimension);
    }

    private void publish(String server, HunterDimension dimension) {
        HunterMapSelection.set(server, dimension, List.copyOf(selected), selectedLengths);
        clear();
        restore(server, dimension);
    }

    private void add(HunterAtlasData.Line line) {
        selected.add(line.id());
        selectedLengths.put(line.id(), line.summary().blocks() / HunterMapViewport.BLOCKS_PER_CHUNK);
    }
}
