package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCheckPoint;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingHold;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassageZones;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import java.util.List;
import java.util.function.LongFunction;

final class HunterLineEnd {
    private static final int CHUNK_CENTRE_BLOCKS = 8;

    record Closing(List<HunterLineTrack> tracks, HunterDimension lineDimension, HunterSideEnd sideEnd, String why, int trailsSeen) {}

    private final HunterLineMeasure measure;
    private final HunterLineCoverage coverage;
    private final HunterPassageZones passageZones;
    private final HunterRouteSession session;
    private final HunterPlayerView player;
    private final HunterRouteRuntime runtime;
    private final HunterCrossingHold hold;
    private final Runnable flownLineNeedsNoAcquisition;
    private final HunterLineUnseen unseen = new HunterLineUnseen();
    private final HunterLinePortalZones portalZones = new HunterLinePortalZones();
    private HunterDimension unseenDimension;

    HunterLineEnd(HunterLineMeasure measure, HunterLineCoverage coverage, HunterPassageZones passageZones, HunterRouteSession session,
                  HunterPlayerView player, HunterRouteRuntime runtime, HunterCrossingHold hold, Runnable flownLineNeedsNoAcquisition) {
        this.measure = measure;
        this.coverage = coverage;
        this.passageZones = passageZones;
        this.session = session;
        this.player = player;
        this.runtime = runtime;
        this.hold = hold;
        this.flownLineNeedsNoAcquisition = flownLineNeedsNoAcquisition;
    }

    void report(Closing closing) {
        measure.log(closing.tracks(), coverage, runtime::log);
        String before = HunterLineReturn.describe(passageZones);
        if (closing.sideEnd() == HunterSideEnd.END_AND_RETURN && session.dimension() == closing.lineDimension()) {
            HunterCrossing made = HunterLineReturn.ensureOpen(passageZones, session.dimension(), arrival(closing.tracks()), closing.tracks().getFirst().id());
            if (made != null) runtime.log("LINE_RETURN_MADE crossing=" + made.id() + " arrival=" + Math.round(made.destination().x()) + "," + Math.round(made.destination().z()));
        }
        boolean ended = closing.sideEnd() != HunterSideEnd.KEEP && passageZones.endSide();
        String side = ended ? "ended" : "none";
        if (ended && closing.sideEnd() == HunterSideEnd.END_AND_RETURN) { endUserCrossingStay(closing.why()); flownLineNeedsNoAcquisition.run(); }
        runtime.log("LINE_END trailsSeen=" + closing.trailsSeen() + " reason=" + closing.why() + " side=" + side + " " + before);
        coverage.report(runtime.world().server(), runtime::log);
        unseenDimension = closing.lineDimension();
        unseen.atEnd(coverage, cellStates(), flight(), runtime::log);
        HunterGrid grid = runtime.regions().grid(unseenDimension);
        if (grid != null) portalZones.atEnd(coverage, probe(grid), runtime::log);
    }

    void observePortals(HunterGrid grid, long tick) {
        portalZones.observe(grid.portals().values(), coverage, probe(grid), HunterCell.key(player.feet().getX() >> 4, player.feet().getZ() >> 4), tick, runtime::log);
    }

    List<HunterLinePortalZones.Observed> takeObserved() { return portalZones.takeObserved(); }

    HunterLinePortalZones.Zone zoneAround(HunterGrid grid, long portalCell) {
        return HunterLinePortalZones.zone(portalCell, HunterLinePortalZones.RADIUS_CHUNKS, probe(grid));
    }

    private HunterLinePortalZones.Probe probe(HunterGrid grid) {
        return new HunterLinePortalZones.Probe(cell -> HunterLineUnseen.cellOf(grid.cell(HunterCell.x(cell), HunterCell.z(cell))), grid::wasReceived,
            cell -> player.loaded(new net.minecraft.util.math.BlockPos(HunterCell.x(cell) * 16 + 8, player.feet().getY(), HunterCell.z(cell) * 16 + 8)));
    }

    private HunterLineUnseen.Flight flight() {
        HunterGrid grid = runtime.regions().grid(unseenDimension);
        return new HunterLineUnseen.Flight(measure.flown(), measure.startedAtMillis(), measure.flownSince(), player.viewDistance(),
            cell -> grid == null || grid.cell(HunterCell.x(cell), HunterCell.z(cell)) == null ? 0 : grid.cell(HunterCell.x(cell), HunterCell.z(cell)).firstSeenAt());
    }

    void reportUnseenAfterEnd() {
        if (unseenDimension != null) unseen.afterEnd(cellStates(), runtime::log);
    }

    private LongFunction<HunterLineUnseen.Cell> cellStates() {
        HunterGrid grid = runtime.regions().grid(unseenDimension);
        return cell -> grid == null ? HunterLineUnseen.Cell.ABSENT : HunterLineUnseen.cellOf(grid.cell(HunterCell.x(cell), HunterCell.z(cell)));
    }

    private HunterCheckPoint arrival(List<HunterLineTrack> tracks) {
        Long entry = measure.start();
        long cell = entry != null ? entry : tracks.getFirst().vertices().getFirst();
        return new HunterCheckPoint(HunterCell.x(cell) * 16 + CHUNK_CENTRE_BLOCKS, player.feet().getY(), HunterCell.z(cell) * 16 + CHUNK_CENTRE_BLOCKS);
    }

    private void endUserCrossingStay(String why) {
        hold.noteStayAfterUserCrossing(false);
        runtime.log("USER_CROSSING_STAY_ENDED reason=line-end why=" + why);
    }
}
