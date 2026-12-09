package com.hunterbuddy.behavior.hunter.map.badges;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasScene;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class HunterBadgeNumbers {
    private boolean on;
    private Map<HunterAtlasData.Mark, Integer> assigned = new HashMap<>();

    boolean on() { return on; }

    void enable(boolean value) {
        on = value;
        if (!value) assigned = new HashMap<>();
    }

    String prefix(HunterAtlasScene.Group group, int limit) {
        if (!on) return "";
        Integer kept = assigned.get(group.marks().getFirst());
        return String.valueOf(kept != null ? kept : limit).replaceAll("\\d", "0") + " ";
    }

    String label(HunterAtlasScene.Group group, String text) {
        if (!on) return text;
        return assigned.computeIfAbsent(group.marks().getFirst(), key -> smallestFree()) + " " + text;
    }

    int of(HunterAtlasScene.Group group) {
        Integer kept = assigned.get(group.marks().getFirst());
        return kept == null ? 0 : kept;
    }

    void keep(List<HunterAtlasBadge> placed) {
        assigned.keySet().retainAll(placed.stream().filter(badge -> badge.kind() == HunterAtlasBadge.Kind.BADGE).map(badge -> badge.group().marks().getFirst()).toList());
    }

    private int smallestFree() {
        int number = 1;
        while (assigned.containsValue(number)) number++;
        return number;
    }
}
