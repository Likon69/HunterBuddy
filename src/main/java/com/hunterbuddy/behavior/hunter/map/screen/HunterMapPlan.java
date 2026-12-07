package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.crossing.returns.HunterReturnPlan;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCoverage;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasPlan;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineFrame;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionPlanner;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineTrack;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineVisits;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegionMemory;
import com.hunterbuddy.behavior.hunter.memory.session.HunterPilotState;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineState;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public final class HunterMapPlan {
    private record Key(List<HunterLineTrack> tracks, int skipped, long seen, HunterReturnPlan.Point point, int transit) {}

    private record Corridor(LongSet cells, Set<Long> visits, Set<Long> visitsOther) {
        static Corridor of(List<HunterLineTrack> tracks, HunterDimension dimension) {
            LongOpenHashSet cells = new LongOpenHashSet();
            for (HunterLineTrack track : tracks) for (long cell : track.cells()) cells.add(cell);
            List<Long> visits = HunterLineVisits.cells(tracks);
            return new Corridor(cells, new HashSet<>(visits), HunterLineVisits.inOtherDimension(visits, dimension.opposite().project(1)));
        }
    }

    private record CoverageOf(long generation, int skipped, boolean live) {}

    private record Work(String server, HunterDimension dimension, List<HunterLineTrack> tracks, List<HunterLineTrack> corridorOf, Corridor corridor,
                        List<HunterLineTrack> drawn, List<HunterLineTrack> frameOf, int frameChunks, List<List<Long>> transit, Long returnCell,
                        HunterAtlasCoverage coverage, CoverageOf coverageKey, boolean rebuild, Collection<Long> seen) {}

    private record Built(Work work, Corridor corridor, int frameChunks, HunterAtlasCoverage coverage, HunterAtlasPlan plan) {}

    private HunterDimension shown;
    private Key published;
    private List<HunterLineTrack> corridorOf;
    private Corridor corridor;
    private List<HunterLineTrack> frameOf;
    private int frameChunks;
    private HunterAtlasCoverage coverage;
    private CoverageOf coverageOf;
    private HunterSelectionPlanner.Job<Built> building;
    private CompletableFuture<HunterPilotState> saved;
    private HunterDimension drawnSaved;
    private boolean savedHandled;

    private static final long MILLIS_PER_TICK = 50;
    private static final long NANOS_PER_MILLI = 1_000_000;

    public synchronized void showSaved(String server, HunterRegionMemory regions) {
        if (savedHandled || server.isEmpty()) return;
        if (saved == null) saved = regions.loadPilotState();
        if (!saved.isDone()) return;
        savedHandled = true;
        HunterPilotState state = saved.join();
        HunterLineState line = state.line();
        if (line == null || line.tracks().isEmpty() || line.invalid() != null) return;
        drawnSaved = line.pending() ? line.dimension().opposite() : line.dimension();
        publish(server, drawnSaved, Corridor.of(line.tracks(), drawnSaved));
        draw(server, drawnSaved, HunterAtlasPlan.of(line.tracks(), List.of(), null));
    }

    private void draw(String server, HunterDimension dimension, HunterAtlasPlan plan) {
        HunterAtlasMaps.atlas(server, dimension).plan(plan);
        HunterAtlasMaps.atlas(server, dimension.opposite()).lineOfOtherDimension(plan.scaled(dimension.project(1)));
    }

    public synchronized void refresh(String server, HunterRoute route) {
        long started = System.nanoTime();
        if (route != null && drawnSaved != null) {
            if (!route.lineRun().lineToFly() && !route.lineRun().detour().held()) retire(server, drawnSaved);
            drawnSaved = null;
        }
        HunterDimension dimension = route == null || !(route.lineRun().lineToFly() || route.lineRun().detour().held()) ? null : route.lineRun().lineDimension();
        if (shown != null && shown != dimension) retire(server, shown);
        shown = dimension;
        if (dimension == null) {
            forget();
            return;
        }
        settle(server);
        HunterAtlasMaps.atlas(server, dimension).botVisitText(route.lineRun().portalExams()::describe);
        double toOther = dimension.opposite().project(1);
        HunterAtlasMaps.atlas(server, dimension.opposite()).botVisitText(cell -> route.lineRun().portalExams().describeProjected(cell, toOther));
        HunterReturnPlan.Point point = returnPoint(route, dimension);
        long returnPointDone = System.nanoTime();
        Key key = new Key(route.lineRun().plannedTracks(), route.lineRun().skippedCount(), route.lineRun().seenCount(), point, route.lineRun().transitLegs().size());
        long keyDone = System.nanoTime();
        if (key.equals(published)) {
            restoreVeil(server, dimension);
            noteSlow(route, "same-key", started, returnPointDone, keyDone, keyDone);
            return;
        }
        if (building != null) return;
        if (point != null && (published == null || !point.equals(published.point()))) {
            route.runtime().log("RETURN_PLAN kind=" + point.kind() + " at=" + HunterCell.x(point.cell()) + "," + HunterCell.z(point.cell())
                + " distance=" + Math.round(point.distance()));
        }
        published = key;
        building = HunterSelectionPlanner.submit(HunterSelectionPlanner.Lane.VEIL, buildOf(work(server, dimension, key, route)));
        noteSlow(route, "submitted", started, returnPointDone, keyDone, System.nanoTime());
    }

    private Work work(String server, HunterDimension dimension, Key key, HunterRoute route) {
        List<HunterLineTrack> drawn = route.lineRun().drawnTracks();
        boolean live = route.lineRun().lineActive();
        CoverageOf now = new CoverageOf(route.lineRun().coverageGeneration(), route.lineRun().skippedCount(), live);
        boolean rebuild = coverage == null || !now.equals(coverageOf);
        Collection<Long> seen;
        if (rebuild) {
            route.lineRun().freshSeenCells();
            seen = live ? route.lineRun().seenCells() : Set.of();
        } else seen = route.lineRun().freshSeenCells();
        return new Work(server, dimension, key.tracks(), corridorOf, corridor, drawn, frameOf, frameChunks, route.lineRun().transitLegs(),
            key.point() == null ? null : key.point().cell(), coverage, now, rebuild, seen);
    }

    private static Supplier<Built> buildOf(Work work) {
        return () -> {
            Corridor built = work.tracks() == work.corridorOf() ? work.corridor() : Corridor.of(work.tracks(), work.dimension());
            if (built != null && built.equals(work.corridor())) built = work.corridor();
            int radius = work.drawn().equals(work.frameOf()) ? work.frameChunks() : HunterLineFrame.radius(work.drawn());
            HunterAtlasCoverage coverage = work.rebuild() ? HunterAtlasCoverage.of(work.drawn(), work.coverageKey().live()) : work.coverage();
            coverage.observe(work.seen());
            HunterAtlasPlan plan = HunterAtlasPlan.withCoverage(work.drawn(), work.transit(), coverage.view(), work.returnCell(), radius);
            return new Built(work, built, radius, coverage, plan);
        };
    }

    private void settle(String server) {
        if (building == null || !building.done()) return;
        HunterSelectionPlanner.Job<Built> finished = building;
        building = null;
        Built built;
        try {
            built = finished.join();
        } catch (RuntimeException failure) {
            HunterBuddyAddon.LOG.warn("HunterBot MAP_PLAN_FAILED reason=" + failure);
            published = null;
            return;
        }
        Work work = built.work();
        if (work.dimension() != shown || !work.server().equals(server)) {
            published = null;
            return;
        }
        if (built.corridor() != corridor) publish(server, work.dimension(), built.corridor());
        corridor = built.corridor();
        corridorOf = work.tracks();
        frameOf = work.drawn();
        frameChunks = built.frameChunks();
        coverage = built.coverage();
        coverageOf = work.coverageKey();
        draw(server, work.dimension(), built.plan());
    }

    private void forget() {
        if (building != null) building.cancel();
        building = null;
        published = null;
        corridorOf = null;
        corridor = null;
        frameOf = null;
        coverage = null;
        coverageOf = null;
    }

    private static void noteSlow(HunterRoute route, String outcome, long started, long returnPointDone, long keyDone, long finished) {
        if ((finished - started) / NANOS_PER_MILLI < MILLIS_PER_TICK) return;
        route.runtime().log("MAP_PLAN_TIMING outcome=" + outcome + " returnPoint=" + (returnPointDone - started) / NANOS_PER_MILLI
            + "ms key=" + (keyDone - returnPointDone) / NANOS_PER_MILLI + "ms submit=" + (finished - keyDone) / NANOS_PER_MILLI
            + "ms total=" + (finished - started) / NANOS_PER_MILLI + "ms");
    }

    private void restoreVeil(String server, HunterDimension dimension) {
        if (corridor == null || corridor.cells().isEmpty() || HunterAtlasMaps.atlas(server, dimension).veilSize() > 0) return;
        corridor = null;
        corridorOf = null;
        published = null;
    }

    private void retire(String server, HunterDimension line) {
        HunterAtlasMaps.atlas(server, line).plan(HunterAtlasPlan.NONE);
        HunterAtlasMaps.atlas(server, line.opposite()).lineOfOtherDimension(HunterAtlasPlan.NONE);
        HunterAtlasMaps.atlas(server, line).veil(LongSets.EMPTY_SET);
        corridor = null;
        corridorOf = null;
        HunterAtlasMaps.atlas(server, line).botVisitText(cell -> null);
        HunterAtlasMaps.atlas(server, line.opposite()).botVisitText(cell -> null);
        HunterMapVisits.showStored(server, line);
        HunterMapVisits.showStored(server, line.opposite());
    }

    private void publish(String server, HunterDimension dimension, Corridor shownCorridor) {
        HunterAtlasMaps.atlas(server, dimension).veil(shownCorridor.cells());
        HunterAtlasMaps.atlas(server, dimension).visits(shownCorridor.visits());
        HunterAtlasMaps.atlas(server, dimension.opposite()).visits(shownCorridor.visitsOther());
    }

    private static HunterReturnPlan.Point returnPoint(HunterRoute route, HunterDimension dimension) {
        List<HunterLineTrack> tracks = route.lineRun().drawnTracks();
        if (tracks.isEmpty() || tracks.getLast().vertices().isEmpty()) return null;
        long end = tracks.getLast().vertices().getLast();
        HunterCrossing crossing = route.passageZones().openCrossing();
        Long entry = route.lineRun().lineStart();
        long arrival = crossing != null ? HunterReturnPlan.arrivalPortalCell(crossing) : entry != null ? entry : tracks.getFirst().vertices().getFirst();
        return HunterReturnPlan.of(route, dimension, end, arrival);
    }
}
