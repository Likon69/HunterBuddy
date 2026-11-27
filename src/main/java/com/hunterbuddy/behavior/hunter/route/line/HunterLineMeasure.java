package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

final class HunterLineMeasure {
    private static final double SHARP_TURN_DEGREES = 60;
    private static final double LATERAL_LOG_CHUNKS = 8;
    private static final int NOT_RESUMED = -1;

    enum Since {
        BEGIN("begin"), RESUME("resume");

        final String label;

        Since(String label) { this.label = label; }
    }

    private Long start;
    private int verticesTargeted;
    private static final int SEGMENT_LOOKBACK = 3;
    private static final int SEGMENT_LOOKAHEAD = 40;
    private List<Long> route = List.of();
    private int segment;
    private int crossings;
    private double squares;
    private int samples;
    private double[] last;
    private int resumedAt = NOT_RESUMED;
    private boolean away;
    private double farthest;
    private final LongSet flown = new LongOpenHashSet();
    private long startedAtMillis;
    private Since flownSince = Since.BEGIN;

    void reset() {
        start = null;
        verticesTargeted = 0;
        route = List.of();
        segment = 0;
        crossings = 0;
        squares = 0;
        samples = 0;
        last = null;
        resumedAt = NOT_RESUMED;
        away = false;
        flown.clear();
        startedAtMillis = 0;
        flownSince = Since.BEGIN;
    }

    void follow(List<HunterLineTrack> tracks) {
        route = HunterLineMeasures.route(tracks, start);
        segment = 0;
        squares = 0;
        samples = 0;
        last = null;
        crossings = HunterLineMeasures.selfCrossings(route);
    }

    void begin(long cell) {
        start = cell;
        startedAtMillis = System.currentTimeMillis();
        flownSince = Since.BEGIN;
    }

    void resume(List<HunterLineTrack> tracks, int track, int vertex) {
        int before = 0;
        for (int at = 0; at < track; at++) before += tracks.get(at).vertices().size();
        resumedAt = before + vertex;
        startedAtMillis = System.currentTimeMillis();
        flownSince = Since.RESUME;
        verticesTargeted = resumedAt;
        segment = Math.max(1, resumedAt + (start != null ? 1 : 0));
    }

    Long start() { return start; }

    void noteTarget() { verticesTargeted++; }

    LongSet flown() { return LongSets.unmodifiable(flown); }

    long startedAtMillis() { return startedAtMillis; }

    Since flownSince() { return flownSince; }

    void sample(double x, double z, Consumer<String> log) {
        last = new double[] {x, z};
        flown.add(HunterCell.key((int) Math.floor(x), (int) Math.floor(z)));
        if (route.size() < 2) return;
        int best = segment;
        double distance = Double.POSITIVE_INFINITY;
        for (int at = Math.max(1, segment - SEGMENT_LOOKBACK); at < Math.min(route.size(), segment + SEGMENT_LOOKAHEAD); at++) {
            double next = HunterLineMeasures.distanceToSegment(x, z, route.get(at - 1), route.get(at));
            if (next < distance) {
                distance = next;
                best = at;
            }
        }
        segment = best;
        squares += distance * distance;
        samples++;
        noteLateral(distance, x, z, log);
    }

    private void noteLateral(double distance, double x, double z, Consumer<String> log) {
        farthest = Math.max(farthest, distance);
        if (distance > LATERAL_LOG_CHUNKS && !away) {
            away = true;
            log.accept(String.format(java.util.Locale.ROOT, "LINE_LATERAL state=away distanceChunks=%.1f at=%d,%d segment=%d of=%d", distance, Math.round(x), Math.round(z), segment, route.size()));
        } else if (distance <= LATERAL_LOG_CHUNKS && away) {
            away = false;
            log.accept(String.format(java.util.Locale.ROOT, "LINE_LATERAL state=back farthestChunks=%.1f segment=%d", farthest, segment));
            farthest = 0;
        }
    }

    void log(List<HunterLineTrack> tracks, HunterLineCoverage coverage, Consumer<String> log) {
        double length = HunterPolyline.length(route);
        double transit = transitLegs(tracks).stream().mapToDouble(HunterPolyline::length).sum();
        long end = tracks.isEmpty() || tracks.getLast().vertices().isEmpty() ? 0 : tracks.getLast().vertices().getLast();
        log.accept("LINE_MEASURE drawnVertices=" + route.size() + " resumedAt=" + (resumedAt == NOT_RESUMED ? "none" : String.valueOf(resumedAt)) + " targeted=" + verticesTargeted
            + " selfCrossings=" + crossings
            + " lateralRmsChunks=" + Math.round(Math.sqrt(squares / Math.max(1, samples)) * 10) / 10.0
            + " turnsOver60PerKm=" + Math.round(10 * HunterLineMeasures.sharpTurns(route, SHARP_TURN_DEGREES) / Math.max(0.001, length * 16 / 1000)) / 10.0
            + " endGapChunks=" + (last == null ? "n/a" : Math.round(Math.hypot(HunterCell.x(end) - last[0], HunterCell.z(end) - last[1])))
            + " corridorCovered=" + coverage.overallPercent() + "% seenFromOtherTrack=" + coverage.seenFromOtherTrackPercent()
            + "% transitShare=" + Math.round(100 * transit / Math.max(0.001, length)) + "% samples=" + samples);
    }

    List<List<Long>> transitLegs(List<HunterLineTrack> tracks) {
        List<List<Long>> legs = new ArrayList<>();
        Long from = start;
        for (HunterLineTrack track : tracks) {
            if (track.vertices().isEmpty()) continue;
            if (from != null) legs.add(List.of(from, track.vertices().getFirst()));
            from = track.vertices().getLast();
        }
        return legs;
    }
}
