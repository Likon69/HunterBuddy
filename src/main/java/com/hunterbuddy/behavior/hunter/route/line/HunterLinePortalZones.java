package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortal;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.LongFunction;
import java.util.function.LongPredicate;

final class HunterLinePortalZones {
    static final int RADIUS_CHUNKS = 5;
    private static final int CHUNK_BLOCKS = 16;
    private static final int DISCOVERY_TICKS = 20;
    private static final int LEAVING_MARGIN = 2;

    record Counts(int planned, int received, int absent, int pending) {}

    record Zone(int cells, int received, int analysed, int absent, int notLoaded) {}

    record Observed(String id, long cell) {}

    enum Reception {
        ABSENT, PENDING, ANALYSED;

        static Reception of(HunterCell cell) {
            if (cell == null) return ABSENT;
            return cell.era() == ChunkEra.UNSEEN ? PENDING : ANALYSED;
        }
    }

    record Probe(LongFunction<Reception> state, LongPredicate received, LongPredicate loaded) {}

    private static final class Tracked {
        final long cell;
        final HunterPortal.Source source;
        final HunterPortal.Marker marker;
        double best = Double.MAX_VALUE;
        boolean nearestDone;

        Tracked(long cell, HunterPortal.Source source, HunterPortal.Marker marker) {
            this.cell = cell;
            this.source = source;
            this.marker = marker;
        }
    }

    private final Map<String, Tracked> tracked = new HashMap<>();
    private final List<Observed> fresh = new ArrayList<>();
    private List<HunterLineTrack> corridorOf;
    private LongOpenHashSet corridor = new LongOpenHashSet();
    private boolean begun;
    private long lastDiscovery = Long.MIN_VALUE / 2;

    static Counts count(Collection<Long> planned, LongPredicate covered, LongFunction<Reception> state, long portalCell, int radius) {
        int inside = 0, absent = 0, pending = 0;
        for (long cell : planned) {
            if (Math.abs(HunterCell.x(cell) - HunterCell.x(portalCell)) > radius || Math.abs(HunterCell.z(cell) - HunterCell.z(portalCell)) > radius) continue;
            inside++;
            if (covered.test(cell)) continue;
            Reception now = state.apply(cell);
            if (now == Reception.ABSENT) absent++;
            else if (now == Reception.PENDING) pending++;
        }
        return new Counts(inside, inside - absent, absent, pending);
    }

    static Zone zone(long portalCell, int radius, Probe probe) {
        int cells = 0, received = 0, analysed = 0, absent = 0, notLoaded = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz > radius * radius) continue;
                long cell = HunterCell.key(HunterCell.x(portalCell) + dx, HunterCell.z(portalCell) + dz);
                cells++;
                boolean got = probe.received().test(cell);
                Reception state = probe.state().apply(cell);
                if (got) received++;
                if (state == Reception.ANALYSED) analysed++;
                if (!got && state == Reception.ABSENT) absent++;
                if (!probe.loaded().test(cell)) notLoaded++;
            }
        }
        return new Zone(cells, received, analysed, absent, notLoaded);
    }

    static String line(String phase, String portal, HunterPortal.Source source, HunterPortal.Marker marker, Counts counts, Zone zone) {
        return "LINE_PORTAL_ZONE phase=" + phase + " portal=" + Integer.toHexString(portal.hashCode()) + " source=" + source + " marker=" + marker + " radiusChunks=" + RADIUS_CHUNKS
            + " scope=corridor planned=" + counts.planned() + " received=" + counts.received() + " absent=" + counts.absent() + " pending=" + counts.pending()
            + " scope=zone cells=" + zone.cells() + " received=" + zone.received() + " analysed=" + zone.analysed() + " absent=" + zone.absent()
            + " notLoaded=" + zone.notLoaded();
    }

    void observe(Collection<HunterPortal> portals, HunterLineCoverage coverage, Probe probe, long playerCell, long tick, Consumer<String> log) {
        List<HunterLineTrack> tracks = coverage.tracks();
        if (tracks.isEmpty()) return;
        if (tracks != corridorOf) {
            corridorOf = tracks;
            corridor = new LongOpenHashSet();
            for (HunterLineTrack track : tracks) corridor.addAll(track.cells());
        }
        if (tick - lastDiscovery >= DISCOVERY_TICKS) {
            lastDiscovery = tick;
            discover(portals, tracks, coverage, probe, log);
        }
        for (Map.Entry<String, Tracked> entry : tracked.entrySet()) noteDistance(entry.getKey(), entry.getValue(), tracks, coverage, probe, playerCell, log);
    }

    List<Observed> takeObserved() {
        List<Observed> taken = List.copyOf(fresh);
        fresh.clear();
        return taken;
    }

    void atEnd(HunterLineCoverage coverage, Probe probe, Consumer<String> log) {
        for (Map.Entry<String, Tracked> entry : tracked.entrySet()) emit("end", entry.getKey(), entry.getValue(), coverage.tracks(), coverage, probe, log);
        tracked.clear();
        fresh.clear();
        corridorOf = null;
        begun = false;
        lastDiscovery = Long.MIN_VALUE / 2;
    }

    private void discover(Collection<HunterPortal> portals, List<HunterLineTrack> tracks, HunterLineCoverage coverage, Probe probe, Consumer<String> log) {
        String phase = begun ? "seen" : "begin";
        begun = true;
        for (HunterPortal portal : portals) {
            if (tracked.containsKey(portal.id())) continue;
            long cell = chunkOf(portal);
            if (!nearCorridor(cell)) continue;
            Tracked entry = new Tracked(cell, portal.source(), portal.marker());
            tracked.put(portal.id(), entry);
            if (portal.source() == HunterPortal.Source.OBSERVED) fresh.add(new Observed(portal.id(), cell));
            emit(phase, portal.id(), entry, tracks, coverage, probe, log);
        }
    }

    private boolean nearCorridor(long portalCell) {
        for (int dx = -RADIUS_CHUNKS; dx <= RADIUS_CHUNKS; dx++) {
            for (int dz = -RADIUS_CHUNKS; dz <= RADIUS_CHUNKS; dz++) {
                if (dx * dx + dz * dz <= RADIUS_CHUNKS * RADIUS_CHUNKS && corridor.contains(HunterCell.key(HunterCell.x(portalCell) + dx, HunterCell.z(portalCell) + dz))) return true;
            }
        }
        return false;
    }

    private void noteDistance(String id, Tracked entry, List<HunterLineTrack> tracks, HunterLineCoverage coverage, Probe probe, long playerCell, Consumer<String> log) {
        if (entry.nearestDone) return;
        double distance = Math.hypot(HunterCell.x(playerCell) - HunterCell.x(entry.cell), HunterCell.z(playerCell) - HunterCell.z(entry.cell));
        if (distance < entry.best) {
            entry.best = distance;
            return;
        }
        if (distance > entry.best + LEAVING_MARGIN) {
            entry.nearestDone = true;
            emit("nearest", id, entry, tracks, coverage, probe, log);
        }
    }

    private static void emit(String phase, String id, Tracked entry, List<HunterLineTrack> tracks, HunterLineCoverage coverage, Probe probe, Consumer<String> log) {
        int planned = 0, received = 0, absent = 0, pending = 0;
        for (int track = 0; track < tracks.size(); track++) {
            var covered = coverage.covered(track);
            Counts counts = count(tracks.get(track).reachable(), covered::contains, probe.state(), entry.cell, RADIUS_CHUNKS);
            planned += counts.planned();
            received += counts.received();
            absent += counts.absent();
            pending += counts.pending();
        }
        log.accept(line(phase, id, entry.source, entry.marker, new Counts(planned, received, absent, pending), zone(entry.cell, RADIUS_CHUNKS, probe)));
    }

    private static long chunkOf(HunterPortal portal) {
        return HunterCell.key((int) Math.floor(portal.x() / CHUNK_BLOCKS), (int) Math.floor(portal.z() / CHUNK_BLOCKS));
    }
}
