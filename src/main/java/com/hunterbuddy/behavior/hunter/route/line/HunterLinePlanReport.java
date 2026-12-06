package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionChains;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionCorridor;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

final class HunterLinePlanReport {
    private HunterLinePlanReport() {}

    static void legs(HunterBandSkeleton.Route route, Consumer<String> log) {
        for (HunterBandSkeleton.Leg leg : route.legs()) {
            double length = 0;
            for (int at = 1; at < leg.points().size(); at++) length += Math.hypot(leg.points().get(at)[0] - leg.points().get(at - 1)[0], leg.points().get(at)[1] - leg.points().get(at - 1)[1]);
            log.accept(String.format(Locale.ROOT, "LINE_LEG kind=%s points=%d length=%.1f", leg.kind(), leg.points().size(), length));
        }
    }

    static void pockets(List<HunterLineTrack> tracks, int view, Consumer<String> log) {
        long started = System.nanoTime();
        List<HunterLinePockets.Result> results = measured(tracks, view);
        double ms = (System.nanoTime() - started) / 1_000_000.0;
        for (int at = 0; at < results.size(); at++) log.accept(HunterLinePockets.describe(at + 1, results.size(), results.get(at), ms));
    }

    static void single(List<HunterSelectionChains.Chain> chains, List<HunterBandSkeleton.Route> routes, List<HunterLineTrack> tracks,
                       HunterLineTracks.Projection projection, Consumer<String> log) {
        long started = System.nanoTime();
        List<HunterLinePockets.Result> results = measured(tracks, projection.view());
        String pruned = pruned(routes), bands = bands(chains, tracks, projection);
        double ms = (System.nanoTime() - started) / 1_000_000.0;
        for (int at = 0; at < results.size(); at++) log.accept(HunterLinePockets.describe(at + 1, results.size(), results.get(at), ms));
        log.accept(pruned);
        log.accept(bands);
    }

    private static List<HunterLinePockets.Result> measured(List<HunterLineTrack> tracks, int view) { return tracks.stream().map(track -> HunterLinePockets.of(track, view)).toList(); }

    static String pruned(List<HunterBandSkeleton.Route> routes) {
        int count = 0, cells = 0;
        double gain = 0;
        for (HunterBandSkeleton.Route route : routes) {
            for (HunterBandSkeleton.Leg leg : route.pruned()) {
                count++;
                cells += leg.points().size();
                gain += leg.yield();
            }
        }
        return String.format(Locale.ROOT, "LINE_PRUNED count=%d cells=%d gain=%.2f", count, cells, gain);
    }

    private static String bands(List<HunterSelectionChains.Chain> chains, List<HunterLineTrack> tracks, HunterLineTracks.Projection projection) {
        LongSet reached = new LongOpenHashSet();
        long inflated = 0;
        for (HunterLineTrack track : tracks) {
            reached.addAll(track.reachable());
            inflated += track.cells().size();
        }
        LongSet bare = new LongOpenHashSet();
        LongSet claimed = new LongOpenHashSet();
        for (HunterSelectionChains.Chain chain : chains) {
            LongSet band = new LongOpenHashSet();
            for (long cell : HunterSelectionCorridor.widen(chain.cells(), chain.width())) if (chain.band().contains(cell)) band.add(cell);
            bare.addAll(HunterLineTracks.corridor(band, projection.factor(), claimed));
        }
        long bareReached = bare.stream().filter(reached::contains).count();
        long inflatedReached = tracks.stream().mapToLong(track -> track.reachable().size()).sum();
        return String.format(Locale.ROOT, "LINE_BAND bare=%d bareReachable=%d%% inflated=%d inflatedReachable=%d%%", bare.size(), percent(bareReached, bare.size()),
            inflated, percent(inflatedReached, inflated));
    }

    private static long percent(long part, long total) { return total == 0 ? 0 : Math.round(100.0 * part / total); }
}
