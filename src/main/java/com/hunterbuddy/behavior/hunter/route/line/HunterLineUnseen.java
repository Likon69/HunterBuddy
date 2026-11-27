package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.LongFunction;
import java.util.function.LongUnaryOperator;

final class HunterLineUnseen {
    private static final int TENTHS = 10;

    enum Cell { ABSENT, PENDING, ANALYSED }

    enum Band { FIRST_TENTH, INTERIOR, LAST_TENTH }

    private final LongSet pending = new LongOpenHashSet();

    record Flight(LongSet flown, long startedAt, HunterLineMeasure.Since since, int viewEnd, LongUnaryOperator firstSeenAt) {}

    void atEnd(HunterLineCoverage coverage, LongFunction<Cell> state, Consumer<String> log) { atEnd(coverage, state, null, log); }

    void atEnd(HunterLineCoverage coverage, LongFunction<Cell> state, Flight flight, Consumer<String> log) {
        pending.clear();
        List<Long> analysedNotMarked = new ArrayList<>();
        List<HunterLineTrack> tracks = coverage.tracks();
        for (int track = 0; track < tracks.size(); track++) {
            Map<Band, Map<Cell, Integer>> counts = new EnumMap<>(Band.class);
            for (Band band : Band.values()) counts.put(band, new EnumMap<>(Cell.class));
            List<Long> vertices = tracks.get(track).vertices();
            double[] arc = arcLengths(vertices);
            int planned = tracks.get(track).reachable().size(), unseen = 0;
            LongSet covered = coverage.covered(track);
            for (long cell : tracks.get(track).reachable()) {
                if (covered.contains(cell)) continue;
                unseen++;
                Cell now = state.apply(cell);
                counts.get(band(vertices, arc, cell)).merge(now, 1, Integer::sum);
                if (now != Cell.ANALYSED) pending.add(cell);
                else analysedNotMarked.add(cell);
            }
            log.accept("LINE_UNSEEN_REACHABLE trace=" + (track + 1) + "/" + tracks.size() + " planned=" + planned + " unseen=" + unseen
                + " firstTenth=" + describe(counts.get(Band.FIRST_TENTH)) + " interior=" + describe(counts.get(Band.INTERIOR)) + " lastTenth=" + describe(counts.get(Band.LAST_TENTH)));
        }
        if (flight != null) {
            String detail = detail(analysedNotMarked, flight, planEstimate(tracks));
            if (detail != null) log.accept(detail);
        }
    }

    static String detail(List<Long> cells, Flight flight, int viewPlanEstimate) {
        if (cells.isEmpty()) return null;
        Map<Integer, Integer> distances = new TreeMap<>();
        int before = 0, during = 0, unknown = 0;
        for (long cell : cells) {
            distances.merge(distance(cell, flight.flown()), 1, Integer::sum);
            long first = flight.firstSeenAt().applyAsLong(cell);
            if (first <= 0) unknown++;
            else if (first < flight.startedAt()) before++;
            else during++;
        }
        StringBuilder dist = new StringBuilder();
        distances.forEach((chunks, count) -> dist.append(dist.isEmpty() ? "" : ",").append(chunks < 0 ? "none" : String.valueOf(chunks)).append(':').append(count));
        return "LINE_UNSEEN_ANALYSED_DETAIL cells=" + cells.size() + " dist=" + dist + " radius=" + flight.viewEnd() + " viewEnd=" + flight.viewEnd()
            + " viewPlanEstimate=" + viewPlanEstimate + " flownSince=" + flight.since().label + " firstSeen=beforeFlight:" + before + ",duringFlight:" + during + ",unknown:" + unknown;
    }

    static int distance(long cell, LongSet flown) {
        if (flown.isEmpty()) return -1;
        double best = Double.POSITIVE_INFINITY;
        for (long chunk : flown) best = Math.min(best, Math.hypot(HunterCell.x(cell) - HunterCell.x(chunk), HunterCell.z(cell) - HunterCell.z(chunk)));
        return (int) Math.floor(best);
    }

    static int planEstimate(List<HunterLineTrack> tracks) {
        double farthest = 0;
        for (HunterLineTrack track : tracks) for (long cell : track.reachable()) {
            farthest = Math.max(farthest, HunterPolyline.project(track.vertices(), HunterPolyline.point(cell)).distance());
        }
        return (int) Math.round(farthest);
    }

    void afterEnd(LongFunction<Cell> state, Consumer<String> log) {
        if (pending.isEmpty()) return;
        int analysed = 0;
        for (long cell : pending) if (state.apply(cell) == Cell.ANALYSED) analysed++;
        log.accept("LINE_UNSEEN_AFTER_END unseenAtLineEnd=" + pending.size() + " analysedSince=" + analysed);
        pending.clear();
    }

    private static String describe(Map<Cell, Integer> counts) {
        return "absent:" + counts.getOrDefault(Cell.ABSENT, 0) + ",pending:" + counts.getOrDefault(Cell.PENDING, 0) + ",analysedNotMarked:" + counts.getOrDefault(Cell.ANALYSED, 0);
    }

    private static double[] arcLengths(List<Long> vertices) {
        double[] arc = new double[vertices.size()];
        for (int at = 1; at < arc.length; at++) arc[at] = arc[at - 1] + HunterPolyline.distance(vertices.get(at - 1), vertices.get(at));
        return arc;
    }

    private static Band band(List<Long> vertices, double[] arc, long cell) {
        if (vertices.size() < 2 || arc[arc.length - 1] == 0) return Band.INTERIOR;
        double cursor = HunterPolyline.project(vertices, HunterPolyline.point(cell)).cursor();
        int index = Math.min((int) Math.floor(cursor), arc.length - 2);
        double along = arc[index] + (cursor - index) * (arc[index + 1] - arc[index]);
        double fraction = along / arc[arc.length - 1];
        return fraction < 1.0 / TENTHS ? Band.FIRST_TENTH : fraction >= 1.0 - 1.0 / TENTHS ? Band.LAST_TENTH : Band.INTERIOR;
    }

    static Cell cellOf(HunterCell cell) {
        if (cell == null) return Cell.ABSENT;
        return cell.era() == ChunkEra.UNSEEN ? Cell.PENDING : Cell.ANALYSED;
    }
}
