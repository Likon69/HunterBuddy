package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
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

    private List<HunterLineTrack> tracks = List.of();
    private final List<LongSet> covered = new ArrayList<>();
    private final List<LongSet> distinct = new ArrayList<>();
    private final List<LongSet> reachable = new ArrayList<>();
    private int[] left = new int[0];
    private LongSet fresh = new LongOpenHashSet();
    private long generation;
    private long seenFromOtherTrack;

    public static List<String> panel(String server) { return PANEL.getOrDefault(String.valueOf(server), List.of()); }

    record Frame(List<HunterLineTrack> tracks, List<LongSet> covered, List<LongSet> distinct, List<LongSet> reachable, int[] left) {}

    static Frame frameOf(List<HunterLineTrack> planned, List<List<Long>> saved) {
        List<LongSet> covered = new ArrayList<>(), distinct = new ArrayList<>(), reachable = new ArrayList<>();
        for (int at = 0; at < planned.size(); at++) {
            reachable.add(new LongOpenHashSet(planned.get(at).reachable()));
            covered.add(at < saved.size() ? new LongOpenHashSet(saved.get(at)) : new LongOpenHashSet());
            distinct.add(new LongOpenHashSet(planned.get(at).cells()));
        }
        int[] left = new int[planned.size()];
        for (int at = 0; at < left.length; at++) left[at] = unseen(reachable.get(at), covered.get(at));
        return new Frame(planned, covered, distinct, reachable, left);
    }

    void planned(String server) {
        PANEL.remove(String.valueOf(server));
        generation++;
    }

    void begin(String server, Frame frame) {
        PANEL.remove(String.valueOf(server));
        install(frame);
    }

    void restore(List<HunterLineTrack> planned, List<List<Long>> saved) { install(frameOf(planned, saved)); }

    private void install(Frame frame) {
        tracks = frame.tracks();
        generation++;
        seenFromOtherTrack = 0;
        covered.clear();
        covered.addAll(frame.covered());
        distinct.clear();
        distinct.addAll(frame.distinct());
        reachable.clear();
        reachable.addAll(frame.reachable());
        fresh = new LongOpenHashSet();
        left = frame.left();
    }

    void follow(List<HunterLineTrack> edited) {
        tracks = edited;
        generation++;
        for (int at = 0; at < edited.size() && at < distinct.size(); at++) {
            distinct.get(at).addAll(edited.get(at).cells());
            reachable.set(at, new LongOpenHashSet(edited.get(at).reachable()));
            left[at] = unseen(at);
        }
    }

    private int unseen(int track) { return unseen(reachable.get(track), covered.get(track)); }

    private static int unseen(LongSet reachable, LongSet covered) {
        int count = 0;
        for (long cell : reachable) if (!covered.contains(cell)) count++;
        return count;
    }

    List<List<Long>> snapshot() { return covered.stream().map(set -> (List<Long>) new ArrayList<>(set)).toList(); }

    void markNear(int flying, HunterGroundPoint at, double radius, LongPredicate loaded) {
        double x = at.x(), z = at.z();
        int reach = (int) Math.ceil(radius);
        int centreX = (int) Math.floor(x), centreZ = (int) Math.floor(z);
        for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
            long cell = HunterCell.key(centreX + dx, centreZ + dz);
            if (Math.hypot(centreX + dx - x, centreZ + dz - z) > radius) continue;
            for (int track = 0; track < tracks.size(); track++) {
                if (!distinct.get(track).contains(cell) || covered.get(track).contains(cell) || !loaded.test(cell)) continue;
                covered.get(track).add(cell);
                fresh.add(cell);
                if (reachable.get(track).contains(cell)) left[track]--;
                if (track != flying) seenFromOtherTrack++;
            }
        }
    }

    boolean seenAround(int track, long vertex, double view) {
        LongSet done = covered.get(track), inside = reachable.get(track);
        int reach = (int) Math.ceil(view), x = HunterCell.x(vertex), z = HunterCell.z(vertex);
        boolean any = false;
        for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
            if (Math.hypot(dx, dz) > view) continue;
            long cell = HunterCell.key(x + dx, z + dz);
            if (!inside.contains(cell)) continue;
            if (!done.contains(cell)) return false;
            any = true;
        }
        return any;
    }

    int remaining(int track) { return left[track]; }

    List<HunterLineTrack> tracks() { return tracks; }

    LongSet covered(int track) { return covered.get(track); }

    long seenCount() { return covered.stream().mapToLong(LongSet::size).sum(); }

    long generation() { return generation; }

    LongSet takeFresh() {
        LongSet taken = fresh;
        fresh = new LongOpenHashSet();
        return taken;
    }

    LongSet seen() {
        LongSet all = new LongOpenHashSet();
        covered.forEach(all::addAll);
        return all;
    }

    long overallPercent() {
        long total = distinct.stream().mapToLong(LongSet::size).sum();
        return total == 0 ? 0 : Math.round(100.0 * covered.stream().mapToLong(LongSet::size).sum() / total);
    }

    long reachablePercent() {
        long total = reachable.stream().mapToLong(LongSet::size).sum();
        long seen = 0;
        for (int track = 0; track < reachable.size(); track++) seen += reachableSeen(track);
        return total == 0 ? 0 : Math.round(100.0 * seen / total);
    }

    private long reachableSeen(int track) { return reachable.get(track).size() - left[track]; }

    long seenFromOtherTrackPercent() {
        long total = distinct.stream().mapToLong(LongSet::size).sum();
        return total == 0 ? 0 : Math.round(100.0 * seenFromOtherTrack / total);
    }

    long percent(int track) {
        int total = reachable.get(track).size();
        return total == 0 ? 0 : Math.round(100.0 * reachableSeen(track) / total);
    }

    void endTrack(int track, Consumer<String> log) {
        log.accept("LINE_COVERAGE trace=" + (track + 1) + "/" + tracks.size() + " covered=" + percent(track) + "% analysed=" + analysedPercent(track) + "%");
    }

    private long analysedPercent(int track) {
        int total = distinct.get(track).size();
        return total == 0 ? 0 : Math.round(100.0 * covered.get(track).size() / total);
    }

    void report(String server) {
        List<String> lines = new ArrayList<>();
        for (int track = 0; track < tracks.size(); track++) {
            int missing = distinct.get(track).size() - covered.get(track).size();
            if (missing == 0) continue;
            lines.add((track + 1) + "/" + tracks.size() + ": " + missing + " not covered, " + percent(track) + "% covered");
        }
        PANEL.put(String.valueOf(server), List.copyOf(lines));
    }
}
