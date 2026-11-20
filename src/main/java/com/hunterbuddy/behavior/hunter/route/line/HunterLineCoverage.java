package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.LongPredicate;

public final class HunterLineCoverage {
    private static final Map<String, List<String>> PANEL = new ConcurrentHashMap<>();
    private static final int TILE = 16;

    private List<HunterLineTrack> tracks = List.of();
    private final List<Set<Long>> covered = new ArrayList<>();
    private final List<Set<Long>> distinct = new ArrayList<>();
    private final List<Map<Long, List<Long>>> tiles = new ArrayList<>();

    public static List<String> panel(String server) { return PANEL.getOrDefault(String.valueOf(server), List.of()); }

    void begin(String server, List<HunterLineTrack> planned) {
        PANEL.remove(String.valueOf(server));
        restore(planned, List.of());
    }

    void restore(List<HunterLineTrack> planned, List<List<Long>> saved) {
        tracks = planned;
        covered.clear();
        distinct.clear();
        tiles.clear();
        for (int at = 0; at < planned.size(); at++) {
            covered.add(at < saved.size() ? new HashSet<>(saved.get(at)) : new HashSet<>());
            distinct.add(new HashSet<>(planned.get(at).cells()));
            tiles.add(index(distinct.get(at)));
        }
    }

    private static Map<Long, List<Long>> index(Set<Long> cells) {
        Map<Long, List<Long>> result = new HashMap<>();
        for (long cell : cells) result.computeIfAbsent(tile(HunterCell.x(cell), HunterCell.z(cell)), key -> new ArrayList<>()).add(cell);
        return result;
    }

    private static long tile(int x, int z) { return HunterCell.key(Math.floorDiv(x, TILE), Math.floorDiv(z, TILE)); }

    List<List<Long>> snapshot() { return covered.stream().map(set -> (List<Long>) new ArrayList<>(set)).toList(); }

    void mark(int track, LongPredicate loaded) {
        if (track < 0 || track >= tracks.size()) return;
        Set<Long> done = covered.get(track);
        for (long cell : distinct.get(track)) if (!done.contains(cell) && loaded.test(cell)) done.add(cell);
    }

    void markNear(int track, double x, double z, double radius, LongPredicate loaded) {
        if (track < 0 || track >= tracks.size()) return;
        Set<Long> done = covered.get(track);
        Map<Long, List<Long>> index = tiles.get(track);
        int lastX = Math.floorDiv((int) Math.floor(x + radius), TILE), lastZ = Math.floorDiv((int) Math.floor(z + radius), TILE);
        for (int tx = Math.floorDiv((int) Math.floor(x - radius), TILE); tx <= lastX; tx++) {
            for (int tz = Math.floorDiv((int) Math.floor(z - radius), TILE); tz <= lastZ; tz++) {
                for (long cell : index.getOrDefault(HunterCell.key(tx, tz), List.of())) {
                    if (!done.contains(cell) && Math.hypot(HunterCell.x(cell) - x, HunterCell.z(cell) - z) <= radius && loaded.test(cell)) done.add(cell);
                }
            }
        }
    }

    long percent(int track) {
        int total = distinct.get(track).size();
        return total == 0 ? 100 : Math.round(100.0 * covered.get(track).size() / total);
    }

    void endTrack(int track, LongPredicate analysed, Consumer<String> log) {
        log.accept("LINE_COVERAGE trace=" + (track + 1) + "/" + tracks.size() + " covered=" + percent(track) + "% analysed=" + analysedPercent(track, analysed) + "%");
    }

    private long analysedPercent(int track, LongPredicate analysed) {
        Set<Long> cells = distinct.get(track);
        if (cells.isEmpty()) return 100;
        long classified = cells.stream().filter(analysed::test).count();
        return Math.round(100.0 * classified / cells.size());
    }

    void report(String server, Consumer<String> log) {
        List<String> lines = new ArrayList<>();
        for (int track = 0; track < tracks.size(); track++) {
            List<Long> cells = tracks.get(track).cells();
            Set<Long> done = covered.get(track);
            int missing = distinct.get(track).size() - done.size();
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
