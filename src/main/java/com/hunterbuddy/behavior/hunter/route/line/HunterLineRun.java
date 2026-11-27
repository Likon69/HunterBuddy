package com.hunterbuddy.behavior.hunter.route.line;

import java.util.Map;
import java.util.HashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.Collections;
import java.util.HashSet;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchControl;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionChains;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.search.HunterSearchSlots;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailFronts;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterMeasurements;
import com.hunterbuddy.behavior.hunter.route.pilot.HunterPilotPosition;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterLineTrails;
import com.hunterbuddy.behavior.hunter.route.pilot.HunterPilotCourse;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.search.HunterSearchRequest;
import com.hunterbuddy.behavior.hunter.search.HunterSearchState;
import com.hunterbuddy.behavior.hunter.search.HunterSearchTarget;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingHold;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapSelection;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassageZones;
import java.util.ArrayList;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionPlanner;
import java.util.List;
import java.util.function.LongPredicate;
import java.util.Objects;
import java.util.Set;
import net.minecraft.util.math.BlockPos;

public final class HunterLineRun {
    private enum Finish {
        FLOWN("LINE_FLOWN", "done: line flown"), CANCELLED("LINE_CANCELLED", "line cancelled");

        private final String reason, text;

        Finish(String reason, String text) { this.reason = reason; this.text = text; }
    }

    private final HunterBranchControl branchControl;
    private final HunterLineTrails lineTrails;
    private final HunterPassageZones passageZones;
    private final HunterPilotPosition position;
    private final HunterNavigation navigation;
    private final HunterRouteSession session;
    private final HunterRunState runState;
    private final HunterSearchSlots search;
    private final HunterPlayerView player;
    private final HunterSettings settings;
    private final HunterRouteRuntime runtime;

    @FunctionalInterface
    public interface CrossOrder {
        String apply(HunterMapOrders.Order order, List<HunterLineTrack> tracks, String text);
    }

    private List<HunterLineTrack> lineTracks = List.of();
    private int lineTrack;
    private final HunterLineCoverage coverage = new HunterLineCoverage();
    private List<Long> lineCells = List.of();
    private int lineIndex;
    private int failedTrack = -1;
    private int failedIndex = -1;
    private long coverageMarkedAt;
    private double lineHeading;
    private String lineText = "";
    private HunterSearchState lineSnapshot;
    private HunterLineOrigin lineOrigin = HunterLineOrigin.SINGLE;
    private HunterSelectionPlanner.Job<List<HunterLineTrack>> planning;
    private double planningHeading;
    private int skipsInRow;
    private final HunterLineMeasure measure = new HunterLineMeasure();
    private final HunterLineEnd end;
    private HunterDimension lineDimension;
    private final Map<Integer, Integer> skipped = new HashMap<>();


    public boolean lineActive() { return lineSnapshot != null; }

    public boolean linePlanned() {
        settlePlanning();
        return !lineCells.isEmpty();
    }

    public boolean planningPending() { return planning != null && !planning.done(); }

    public boolean lineToFly() { return lineActive() || linePlanned(); }

    public void planLine(HunterSelectionChains.Axis half, HunterDimension from, double heading, LongPredicate trail) {
        cancelPlanning();
        HunterLineTracks.Projection projection = HunterLineTracks.projection(from, settings, player.viewDistance());
        planningHeading = heading;
        planning = HunterSelectionPlanner.submit(HunterSelectionPlanner.Lane.FLIGHT, () -> HunterLineTracks.ordered(List.of(HunterSelectionChains.single(half, trail, projection.viewCells())), projection, runtime::log));
    }

    private void cancelPlanning() {
        if (planning != null) planning.cancel();
        planning = null;
    }

    private void settlePlanning() {
        if (planning == null || !planning.done()) return;
        HunterSelectionPlanner.Job<List<HunterLineTrack>> finished = planning;
        planning = null;
        List<HunterLineTrack> tracks;
        try {
            tracks = finished.join();
        } catch (RuntimeException failure) {
            runtime.log("LINE_PLAN_FAILED reason=" + failure);
            clearPlannedLine();
            return;
        }
        if (tracks.isEmpty() || tracks.getFirst().vertices().isEmpty()) {
            clearPlannedLine();
            noteLineText("no line: the band is empty");
            return;
        }
        HunterLineTrack track = tracks.getFirst();
        plan(List.of(track), planningHeading, "line: " + Math.round(HunterPolyline.length(track.vertices())) + " chunks, other half not flown", HunterLineOrigin.SINGLE);
    }

    public void planSelection(List<HunterLineTrack> tracks, double heading, String text) { HunterLinePlanReport.pockets(tracks, player.viewDistance(), runtime::log); plan(tracks, heading, text, HunterLineOrigin.SELECTION); }

    private void plan(List<HunterLineTrack> tracks, double heading, String text, HunterLineOrigin origin) {
        lineOrigin = origin;
        skipped.clear();
        lineDimension = session.dimension().opposite();
        double toArrival = session.dimension().project(1);
        lineTracks = HunterLineVisits.launched(origin, tracks, toArrival, player, runtime, session, text);
        if (lineTracks.isEmpty()) {
            clearPlannedLine();
            return;
        }
        lineTrack = 0;
        lineCells = lineTracks.getFirst().vertices();
        lineHeading = heading;
        lineText = text;
        measure.reset();
        if (origin == HunterLineOrigin.SELECTION) measure.begin(HunterCell.key((int) Math.floor(player.x() / 16 * toArrival), (int) Math.floor(player.z() / 16 * toArrival)));
        coverage.begin(runtime.world().server(), lineTracks);
    }

    public List<HunterLineTrack> plannedTracks() {
        settlePlanning();
        return lineTracks;
    }

    public Long lineStart() { return measure.start(); }

    public long seenCount() { return lineActive() ? coverage.seenCount() : 0; }

    public Set<Long> seenCells() { return lineActive() ? coverage.seen() : null; }

    public int coveragePercent() {
        if (lineActive()) return (int) coverage.reachablePercent();
        return lineToFly() ? (int) Math.round(HunterLineTracks.plannedPercent(lineTracks)) : -1;
    }

    public HunterDimension lineDimension() { return lineDimension; }

    public List<List<Long>> transitLegs() { return measure.transitLegs(lineTracks); }

    public void clearPlannedLine() {
        cancelPlanning();
        lineTracks = List.of();
        lineTrack = 0;
        lineCells = List.of();
        lineText = "";
        lineOrigin = HunterLineOrigin.SINGLE;
    }

    public void beginLine() {
        settlePlanning();
        double x = player.x() / 16;
        double z = player.z() / 16;
        lineDimension = session.dimension();
        measure.begin(HunterCell.key((int) Math.floor(x), (int) Math.floor(z)));
        if (lineOrigin == HunterLineOrigin.SELECTION) {
            List<HunterLineTrack> planned = lineTracks;
            long started = System.nanoTime();
            lineTracks = HunterLineOrder.of(planned, x, z);
            runtime.log(HunterLineOrder.describe(lineTracks, planned, new HunterGroundPoint(x, z), (System.nanoTime() - started) / 1_000_000));
            lineTrack = 0;
            lineCells = lineTracks.getFirst().vertices();
            coverage.begin(runtime.world().server(), lineTracks);
        }
        measure.follow(lineTracks);
        int start = HunterLineStart.start();
        lineSnapshot = search.state();
        beginLineTrails();
        search.begin(new HunterSearchRequest(session.dimension(), runState.clockTick(), HunterSearchRequest.Reason.USER_LINE));
        lineIndex = start - 1;
        runtime.log("LINE_BEGIN vertices=" + lineCells.size() + " start=" + start + " " + HunterLineStart.describe(lineCells, x, z, lineHeading));
        advanceLine();
    }

    public void advanceLine() {
        skipsInRow = 0;
        stepLine();
    }

    private void stepLine() {
        lineIndex = HunterLineVisits.advance(lineTracks, lineTrack, lineIndex, runtime::log);
        aimAtVertex();
    }

    private void aimAtVertex() {
        failedTrack = -1;
        skipForbiddenVertices();
        while (lineIndex >= lineCells.size()) {
            coverage.endTrack(lineTrack, runtime::log);
            if (lineTrack + 1 >= lineTracks.size()) {
                finishLine(Finish.FLOWN);
                return;
            }
            enterTrack(lineTrack + 1);
            skipSeenTracks();
            skipForbiddenVertices();
        }
        long vertex = lineCells.get(lineIndex);
        measure.noteTarget();
        search.noteTarget(new HunterSearchTarget(HunterSearchTarget.Kind.USER_LINE, session.dimension(), HunterCell.x(vertex),
            HunterCell.z(vertex), "line:" + lineTrack + ":" + lineIndex, List.of("line")));
        runtime.log("LINE_VERTEX track=" + (lineTrack + 1) + "/" + lineTracks.size() + " index=" + lineIndex + " of=" + lineCells.size());
    }

    private void skipForbiddenVertices() {
        while (lineIndex < lineCells.size() && navigation.trailExclusions().forbidden(lineCells.get(lineIndex))) {
            runtime.log("LINE_SKIP reason=forbidden vertex=" + lineIndex);
            lineIndex++;
        }
    }

    private void skipSeenTracks() {
        while (lineIndex < lineCells.size() && coverage.remaining(lineTrack) == 0) {
            runtime.log("LINE_TRACK_SEEN " + (lineTrack + 1) + "/" + lineTracks.size() + " id=" + lineTracks.get(lineTrack).id() + " corridor already seen");
            skipped.put(lineTrack, 0);
            if (lineTrack + 1 >= lineTracks.size()) {
                lineIndex = lineCells.size();
                return;
            }
            enterTrack(lineTrack + 1);
        }
    }

    private void enterTrack(int track) {
        lineTrack = track;
        lineCells = lineTracks.get(track).vertices();
        lineIndex = 0;
        runtime.log("LINE_TRACK " + (track + 1) + "/" + lineTracks.size() + " id=" + lineTracks.get(track).id());
    }

    private boolean cellAnalysed(long cell) {
        HunterGrid grid = runtime.regions().grid();
        return grid != null && grid.cell(HunterCell.x(cell), HunterCell.z(cell)) != null;
    }

    public HunterLineState lineState(boolean selectionCrossing, long crossCell) {
        if (lineActive()) return new HunterLineState(session.dimension(), lineTracks, coverage.snapshot(), lineTrack, Math.max(0, lineIndex),
            lineHeading, lineText, false, 0);
        return selectionCrossing && linePlanned() ? new HunterLineState(session.dimension(), lineTracks, List.of(), 0, 0, lineHeading,
            lineText, true, crossCell) : null;
    }

    public void restoreLine(HunterLineState saved, CrossOrder crossOrder) {
        if (saved == null) return;
        String reason = HunterLineResume.lost(saved, session.dimension(), lineActive());
        if (reason == null && saved.pending()) reason = HunterLineResume.pendingCrossing(saved, session.dimension(), crossOrder);
        if (reason == null && saved.pending()) {
            runtime.log("LINE_PENDING_RESUMED tracks=" + saved.tracks().size());
            HunterMapOrders.running(runtime.world().server(), "selection resumed: waiting to cross");
            return;
        }
        if (reason != null) {
            runtime.log("LINE_LOST reason=" + reason);
            HunterMapOrders.refuse(runtime.world().server(), "selection lost: " + reason);
            return;
        }
        lineDimension = session.dimension();
        lineTracks = saved.tracks();
        lineTrack = saved.track();
        lineCells = lineTracks.get(lineTrack).vertices();
        lineHeading = saved.heading();
        lineText = saved.text();
        coverage.restore(lineTracks, saved.covered());
        measure.follow(lineTracks);
        lineSnapshot = search.state();
        beginLineTrails();
        search.begin(new HunterSearchRequest(session.dimension(), runState.clockTick(), HunterSearchRequest.Reason.USER_LINE));
        lineIndex = saved.vertex() - 1;
        measure.resume(lineTracks, lineTrack, saved.vertex());
        runtime.log("LINE_RESUMED track=" + (lineTrack + 1) + "/" + lineTracks.size() + " vertex=" + saved.vertex() + " " + HunterLineReturn.describe(passageZones));
        HunterMapOrders.running(runtime.world().server(), "selection resumed " + (lineTrack + 1) + "/" + lineTracks.size());
        advanceLine();
    }

    public void skipLineVertex(String reason, int attempt) {
        runtime.log("LINE_SKIP reason=" + reason + " attempt=" + attempt + " vertex=" + lineIndex);
        failedTrack = -1;
        int skipped = skipsInRow + 1;
        if (skipped >= settings.integer("line-vertex-skips")) {
            endLine("too many vertices skipped in a row (" + skipped + ", last: " + reason + ")", sideEndWhenFlown());
            return;
        }
        stepLine();
        skipsInRow = skipped;
    }

    public void failLineVertex(String reason) {
        if (failedTrack == lineTrack && failedIndex == lineIndex) {
            skipLineVertex(reason, 2);
            return;
        }
        failedTrack = lineTrack;
        failedIndex = lineIndex;
        runtime.log("LINE_RETRY reason=" + reason + " attempt=1 vertex=" + lineIndex);
        long vertex = lineCells.get(lineIndex);
        search.noteTarget(new HunterSearchTarget(HunterSearchTarget.Kind.USER_LINE, session.dimension(), HunterCell.x(vertex),
            HunterCell.z(vertex), "line:" + lineTrack + ":" + lineIndex, List.of("line")));
    }

    public void markLineCoverage() {
        if (!lineActive() || runState.clockTick() - coverageMarkedAt < HunterPilotCourse.PASS_TICKS) return;
        coverageMarkedAt = runState.clockTick();
        measure.sample(player.x() / 16, player.z() / 16, runtime::log);
        coverage.markNear(lineTrack, new HunterGroundPoint(player.x() / 16, player.z() / 16), player.viewDistance(), this::cellAnalysed);
        if (coverage.remaining(lineTrack) == 0) {
            skipSection();
        }
    }

    private void skipSection() {
        runtime.log("LINE_SECTION_SEEN " + (lineTrack + 1) + "/" + lineTracks.size() + " id=" + lineTracks.get(lineTrack).id() + " every reachable cell is already seen");
        skipped.putIfAbsent(lineTrack, Math.max(0, lineIndex));
        lineIndex = lineCells.size() - 1;
        stepLine();
    }

    public int skippedCount() { return skipped.size(); }

    public List<HunterLineTrack> drawnTracks() {
        List<HunterLineTrack> drawn = new ArrayList<>();
        for (int track = 0; track < lineTracks.size(); track++) {
            HunterLineTrack planned = lineTracks.get(track);
            Integer cut = skipped.get(track);
            if (cut == null) drawn.add(planned);
            else if (cut > 0) drawn.add(new HunterLineTrack(planned.id(), planned.cells(), planned.vertices().subList(0, cut), planned.reachable(), planned.kinds().subList(0, cut)));
        }
        return drawn;
    }

    public void logMeasureAtStop() {
        if (lineActive()) measure.log(lineTracks, coverage, runtime::log);
    }

    public void retrack(HunterLineVisits.Edit edit) {
        Long aimed = lineIndex >= 0 && lineIndex < lineCells.size() ? lineCells.get(lineIndex) : null;
        lineTracks = edit.apply(lineTracks, lineTrack, Math.max(0, lineIndex));
        lineCells = lineTracks.get(lineTrack).vertices();
        measure.follow(lineTracks);
        coverage.follow(lineTracks);
        boolean stillAimed = lineIndex < lineCells.size() && aimed != null && aimed.equals(lineCells.get(lineIndex));
        if (aimed != null && !stillAimed) aimAtVertex();
    }
    public void reportUnseenAfterEnd() { end.reportUnseenAfterEnd(); }

    public void cancelLine() {
        if (lineActive()) finishLine(Finish.CANCELLED);
    }

    public void abandonLine(String why) { endLine(why, sideEnd()); }

    private HunterSideEnd sideEnd() { return HunterSideEnd.at(lineOrigin, false); }

    private HunterSideEnd sideEndWhenFlown() { return HunterSideEnd.at(lineOrigin, true); }

    private void endLine(String why, HunterSideEnd sideEnd) {
        dropLine(why, sideEnd);
        orderDone(why, "cross here: line ended: " + why);
        if (sideEnd == HunterSideEnd.END_AND_RETURN) clearMapSelection("line-gave-up");
    }

    private void clearMapSelection(String reason) {
        HunterMapSelection.clear(runtime.world().server());
        runtime.log("MAP_SELECTION_CLEARED reason=" + reason);
    }

    private void orderDone(String reason, String shown) {
        runtime.log("MAP_ORDER kind=cross-cell state=done reason=line ended: " + reason);
        HunterMapOrders.ended(runtime.world().server(), shown);
    }

    void dropLine(String why, HunterSideEnd sideEnd) {
        observeLineTrails();
        end.report(new HunterLineEnd.Closing(lineTracks, lineDimension, sideEnd, why, lineTrailsSeen()));
        HunterSearchState saved = lineSnapshot;
        lineSnapshot = null;
        search.end(why);
        boolean otherDimension = saved.request() != null && saved.request().dimension() != session.dimension();
        search.restore(otherDimension ? new HunterSearchState(null, null, null, saved.islands()) : saved);
        clearPlannedLine();
    }

    private void finishLine(Finish finish) {
        boolean selection = lineOrigin == HunterLineOrigin.SELECTION;
        double cap = arrivalHeading();
        dropLine(finish.reason, finish == Finish.FLOWN ? sideEndWhenFlown() : sideEnd());
        if (!selection && finish != Finish.FLOWN) branchControl.beginArrivalAcquisition(cap);
        orderDone(finish.text, "cross here: " + finish.text);
        if (finish == Finish.FLOWN && selection) clearMapSelection("line-flown");
    }

    private double arrivalHeading() {
        int to = Math.min(lineIndex, lineCells.size() - 1);
        int from = Math.max(0, to - 1);
        return to > from ? Math.atan2(HunterCell.z(lineCells.get(to)) - HunterCell.z(lineCells.get(from)),
            HunterCell.x(lineCells.get(to)) - HunterCell.x(lineCells.get(from))) : lineHeading;
    }

    public List<Long> lineCells() { return lineCells; }

    public int lineIndex() { return lineIndex; }

    public HunterSearchState lineSnapshot() { return lineSnapshot; }

    public String lineText() { return lineText; }

    public void noteLineText(String value) { lineText = value; }



    public void beginLineTrails() { lineTrails.begin(HunterCell.key(navigation.x(), navigation.z())); }
    public int lineTrailsSeen() { return lineTrails.count(); }
    public void observeLineTrails() {
        if (!lineActive() || runtime.world().dimension() != session.dimension()) return;
        position.refreshGrid();
        if (position.grid() == null || lineCells().size() < 2) return;
        long started = System.nanoTime();
        try {
            lineTrails.observe(position.grid(), session.dimension(), lineCells(),
                lineCells().get(Math.clamp(lineIndex(), 0, lineCells().size() - 1)),
                HunterCell.key(navigation.x(), navigation.z()), HunterTrailFronts.radius(position.grid(), player.viewDistance()),
                    settings.decimal("crossing-angle"));
        } finally {
            runState.noteTiming(HunterMeasurements::lineTrails, System.nanoTime() - started);
        }
    }


    public HunterLineRun(HunterBranchControl branchControl, HunterLineTrails lineTrails, HunterPassageZones passageZones, HunterPilotPosition position,
                         HunterNavigation navigation, HunterRouteSession session, HunterRunState runState, HunterSearchSlots search,
                         HunterPlayerView player, HunterSettings settings, HunterRouteRuntime runtime, HunterCrossingHold hold) {
        this.branchControl = branchControl;
        this.lineTrails = lineTrails;
        this.passageZones = passageZones;
        this.position = position;
        this.navigation = navigation;
        this.session = session;
        this.runState = runState;
        this.search = search;
        this.player = player;
        this.settings = settings;
        this.runtime = runtime;
        this.end = new HunterLineEnd(measure, coverage, passageZones, session, player, runtime, hold, branchControl::flownLineNeedsNoAcquisition);
    }

}
