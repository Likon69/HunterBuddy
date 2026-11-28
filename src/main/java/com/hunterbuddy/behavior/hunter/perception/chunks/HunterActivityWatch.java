package com.hunterbuddy.behavior.hunter.perception.chunks;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

final class HunterActivityWatch {
    static final int MEMORY = 64;

    record Reading(long activity, boolean ended, boolean complete, int eras) {
        boolean clean() { return !ended && complete && eras <= 1; }
    }

    private final Consumer<String> log;
    private final Map<HunterDimension, Deque<Long>> history = new EnumMap<>(HunterDimension.class);

    HunterActivityWatch(Consumer<String> log) { this.log = log; }

    void note(HunterDimension dimension, int chunkX, int chunkZ, Reading reading, double factor) {
        if (!reading.clean()) return;
        Deque<Long> before = history.computeIfAbsent(dimension, ignored -> new ArrayDeque<>());
        if (dropped(reading.activity(), List.copyOf(before), factor)) {
            log.accept("HunterBot ACTIVITY_DROP dim=" + dimension + " window=" + chunkX + "," + chunkZ + " activity=" + reading.activity() + " median=" + median(List.copyOf(before)) + " factor=" + factor);
        }
        before.addLast(reading.activity());
        if (before.size() > MEMORY) before.removeFirst();
    }

    static boolean dropped(long activity, List<Long> previous, double factor) { return !previous.isEmpty() && activity * factor < median(previous); }

    static double median(List<Long> values) {
        List<Long> sorted = new ArrayList<>(values);
        sorted.sort(Long::compare);
        return sorted.get(sorted.size() / 2);
    }
}
