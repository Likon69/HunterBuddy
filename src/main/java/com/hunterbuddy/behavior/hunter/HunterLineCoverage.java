package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.LongPredicate;

final class HunterLineCoverage {
    private static final Map<String, List<String>> PANEL = new ConcurrentHashMap<>();

    private List<HunterLineTrack> tracks = List.of();
    private final List<Set<Long>> covered = new ArrayList<>();

    static List<String> panel(String server) { return PANEL.getOrDefault(String.valueOf(server), List.of()); }

    void begin(String server, List<HunterLineTrack> planned) {
        PANEL.remove(String.valueOf(server));
        tracks = planned;
        covered.clear();
        planned.forEach(track -> covered.add(new HashSet<>()));
    }

    void restore(List<HunterLineTrack> planned, List<List<Long>> saved) {
        tracks = planned;
        covered.clear();
        for (int at = 0; at < planned.size(); at++) covered.add(at < saved.size() ? new HashSet<>(saved.get(at)) : new HashSet<>());
    }

    List<List<Long>> snapshot() { return covered.stream().map(set -> (List<Long>) new ArrayList<>(set)).toList(); }

    void mark(int track, LongPredicate loaded) {
        if (track < 0 || track >= tracks.size()) return;
        Set<Long> done = covered.get(track);
        for (long cell : tracks.get(track).cells()) if (!done.contains(cell) && loaded.test(cell)) done.add(cell);
    }

    void markNear(int track, double x, double z, double radius, LongPredicate loaded) {
        mark(track, cell -> Math.hypot(HunterCell.x(cell) - x, HunterCell.z(cell) - z) <= radius && loaded.test(cell));
    }

    long percent(int track) {
        int total = tracks.get(track).cells().size();
        return total == 0 ? 100 : Math.round(100.0 * covered.get(track).size() / total);
    }

    void endTrack(int track, Consumer<String> log) {
        log.accept("LINE_COVERAGE trace=" + (track + 1) + "/" + tracks.size() + " covered=" + percent(track) + "%");
    }

    void report(String server, Consumer<String> log) {
        List<String> lines = new ArrayList<>();
        for (int track = 0; track < tracks.size(); track++) {
            List<Long> cells = tracks.get(track).cells();
            Set<Long> done = covered.get(track);
            int missing = cells.size() - done.size();
            if (missing == 0) continue;
            lines.add((track + 1) + "/" + tracks.size() + ": " + missing + " not covered, " + percent(track) + "% covered");
            log.accept("LINE_NOT_COVERED trace=" + (track + 1) + "/" + tracks.size() + " id=" + tracks.get(track).id() + " cells=" + missing + " runs=" + runs(cells, done));
        }
        PANEL.put(String.valueOf(server), List.copyOf(lines));
    }

    private static List<String> runs(List<Long> cells, Set<Long> done) {
        List<String> runs = new ArrayList<>();
        int from = -1;
        for (int at = 0; at <= cells.size(); at++) {
            boolean missing = at < cells.size() && !done.contains(cells.get(at));
            if (missing && from < 0) from = at;
            if (!missing && from >= 0) {
                runs.add(HunterCell.x(cells.get(from)) + "," + HunterCell.z(cells.get(from)) + ">" + HunterCell.x(cells.get(at - 1)) + "," + HunterCell.z(cells.get(at - 1)));
                from = -1;
            }
        }
        return runs;
    }
}
