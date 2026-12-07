package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.crossing.returns.HunterReturnPlan;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCoverage;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasPlan;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineFrame;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineTrack;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineVisits;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegionMemory;
import com.hunterbuddy.behavior.hunter.memory.session.HunterPilotState;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineState;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public final class HunterMapPlan {
    private record Key(List<HunterLineTrack> tracks, int skipped, long seen, HunterReturnPlan.Point point, int transit) {}

    private HunterDimension shown;
    private Key published;
    private List<HunterLineTrack> corridorOf;
    private List<HunterLineTrack> frameOf;
    private int frameChunks;
    private HunterAtlasCoverage coverage;
    private record CoverageOf(long generation, int skipped, boolean live) {}

    private CoverageOf coverageOf;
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
        publishCorridor(server, drawnSaved, line.tracks());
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
            published = null;
            corridorOf = null;
            frameOf = null;
            coverage = null;
            coverageOf = null;
            return;
        }
        HunterAtlasMaps.atlas(server, dimension).botVisitText(route.lineRun().portalExams()::describe);
        double toOther = dimension.opposite().project(1);
        HunterAtlasMaps.atlas(server, dimension.opposite()).botVisitText(cell -> route.lineRun().portalExams().describeProjected(cell, toOther));
        HunterReturnPlan.Point point = returnPoint(route, dimension);
        long returnPointDone = System.nanoTime();
        Key key = new Key(route.lineRun().plannedTracks(), route.lineRun().skippedCount(), route.lineRun().seenCount(), point, route.lineRun().transitLegs().size());
        long keyDone = System.nanoTime();
        if (key.equals(published)) {
            restoreVeil(server, dimension, key.tracks());
            noteSlow(route, "same-key", started, returnPointDone, keyDone, keyDone, keyDone, keyDone);
            return;
        }
        if (point != null && (published == null || !point.equals(published.point()))) {
            route.runtime().log("RETURN_PLAN kind=" + point.kind() + " at=" + HunterCell.x(point.cell()) + "," + HunterCell.z(point.cell())
                + " distance=" + Math.round(point.distance()));
        }
        published = key;
        long compared = System.nanoTime();
        publishCorridor(server, dimension, key.tracks());
        long corridorDone = System.nanoTime();
        List<HunterLineTrack> drawn = route.lineRun().drawnTracks();
        if (!drawn.equals(frameOf)) {
            frameChunks = HunterLineFrame.radius(drawn);
            frameOf = drawn;
        }
        HunterAtlasPlan plan = HunterAtlasPlan.withCoverage(drawn, route.lineRun().transitLegs(), coverageOf(route).view(),
            point == null ? null : point.cell(), frameChunks);
        long planDone = System.nanoTime();
        draw(server, dimension, plan);
        noteSlow(route, "published", started, returnPointDone, compared, corridorDone, planDone, System.nanoTime());
    }

    private HunterAtlasCoverage coverageOf(HunterRoute route) {
        boolean live = route.lineRun().lineActive();
        CoverageOf now = new CoverageOf(route.lineRun().coverageGeneration(), route.lineRun().skippedCount(), live);
        if (coverage == null || !now.equals(coverageOf)) {
            coverage = HunterAtlasCoverage.of(route.lineRun().drawnTracks(), live);
            coverageOf = now;
            route.lineRun().freshSeenCells();
            if (live) coverage.observe(route.lineRun().seenCells());
        } else coverage.observe(route.lineRun().freshSeenCells());
        return coverage;
    }

    private static void noteSlow(HunterRoute route, String outcome, long started, long returnPointDone, long compared, long corridorDone, long planDone, long finished) {
        if ((finished - started) / NANOS_PER_MILLI < MILLIS_PER_TICK) return;
        route.runtime().log("MAP_PLAN_TIMING outcome=" + outcome + " returnPoint=" + (returnPointDone - started) / NANOS_PER_MILLI
            + "ms key=" + (compared - returnPointDone) / NANOS_PER_MILLI + "ms corridor=" + (corridorDone - compared) / NANOS_PER_MILLI
            + "ms plan=" + (planDone - corridorDone) / NANOS_PER_MILLI + "ms atlas=" + (finished - planDone) / NANOS_PER_MILLI
            + "ms total=" + (finished - started) / NANOS_PER_MILLI + "ms");
    }

    private void restoreVeil(String server, HunterDimension dimension, List<HunterLineTrack> tracks) {
        if (HunterAtlasMaps.atlas(server, dimension).veilSize() > 0) return;
        corridorOf = null;
        publishCorridor(server, dimension, tracks);
    }

    private void retire(String server, HunterDimension line) {
        HunterAtlasMaps.atlas(server, line).plan(HunterAtlasPlan.NONE);
        HunterAtlasMaps.atlas(server, line.opposite()).lineOfOtherDimension(HunterAtlasPlan.NONE);
        HunterAtlasMaps.atlas(server, line).veil(Set.of());
        HunterAtlasMaps.atlas(server, line).botVisitText(cell -> null);
        HunterAtlasMaps.atlas(server, line.opposite()).botVisitText(cell -> null);
        HunterMapVisits.showStored(server, line);
        HunterMapVisits.showStored(server, line.opposite());
    }

    private void publishCorridor(String server, HunterDimension dimension, List<HunterLineTrack> tracks) {
        if (tracks == corridorOf) return;
        corridorOf = tracks;
        Set<Long> corridor = new HashSet<>();
        for (HunterLineTrack track : tracks) corridor.addAll(track.cells());
        HunterAtlasMaps.atlas(server, dimension).veil(corridor);
        HunterAtlasMaps.atlas(server, dimension).visits(new HashSet<>(HunterLineVisits.cells(tracks)));
        HunterAtlasMaps.atlas(server, dimension.opposite()).visits(HunterLineVisits.inOtherDimension(HunterLineVisits.cells(tracks), dimension.opposite().project(1)));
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
