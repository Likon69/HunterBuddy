package com.hunterbuddy.behavior.hunter.route.line;

import java.util.Map;
import java.util.HashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.Collections;
import java.util.HashSet;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchControl;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterLineZone;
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
import com.hunterbuddy.behavior.hunter.route.orders.HunterLineOrderEnd;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.search.HunterSearchRequest;
import com.hunterbuddy.behavior.hunter.search.HunterSearchState;
import com.hunterbuddy.behavior.hunter.search.HunterSearchTarget;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingHold;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassageZones;
import java.util.ArrayList;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionPlanner;
import java.util.List;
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
    private HunterSelectionPlanner.Job<Opening> opening;
    private int skipsInRow;
    private final HunterLineMeasure measure = new HunterLineMeasure();
    private final HunterLineEnd end;
    private final HunterLineOrderEnd orderEnd;
    private final HunterPortalExams exams = new HunterPortalExams();
    private final HunterPortalExaminer examiner;
    private final HunterLineDetour detour;
    private final HunterTrailCrossing crossing;
    private boolean arrivedNormally;
    private boolean launchedHere;
    private final LongOpenHashSet lookCells = new LongOpenHashSet();
    private HunterDimension lineDimension;
    private final Map<Integer, Integer> skipped = new HashMap<>();


    private record Opening(List<HunterLineTrack> ordered, HunterLineCoverage.Frame frame, HunterDimension dimension, double x, double z, String described) {}

    public boolean lineActive() {
        settleOpening();
        return lineSnapshot != null;
    }

    public boolean launchedHere() { return launchedHere; }

    public boolean selectionLine() { return lineOrigin == HunterLineOrigin.SELECTION; }

    public boolean linePlanned() {
        settlePlanning();
        settleOpening();
        return !lineCells.isEmpty();
    }

    public boolean planningPending() { return planning != null && !planning.done(); }

    public boolean lineToFly() { return lineActive() || linePlanned(); }

    private void cancelPlanning() {
        if (planning != null) planning.cancel();
        planning = null;
        cancelOpening();
    }

    private void cancelOpening() {
        if (opening != null) opening.cancel();
        opening = null;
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

    public void planSelection(List<HunterLineTrack> tracks, double heading, String text) { plan(tracks, heading, text, HunterLineOrigin.SELECTION); }

    public void planSelectionHere(List<HunterLineTrack> tracks, double heading, String text, HunterDimension selected) {
        plan(tracks, heading, text, HunterLineOrigin.SELECTION, selected);
        launchedHere = true;
    }

    private void plan(List<HunterLineTrack> tracks, double heading, String text, HunterLineOrigin origin) { plan(tracks, heading, text, origin, session.dimension()); }

    private void plan(List<HunterLineTrack> tracks, double heading, String text, HunterLineOrigin origin, HunterDimension selected) {
        cancelOpening();
        lineOrigin = origin;
        launchedHere = false;
        skipped.clear();
        lineDimension = selected.opposite();
        double toArrival = lineDimension == session.dimension() ? 1 : session.dimension().project(1);
        HunterDimension planned = lineDimension;
        lineTracks = HunterLineVisits.launched(origin, tracks, toArrival, selected.project(1), selected, player, runtime, text,
            cell -> HunterLineZone.contains(runtime.world().server(), planned, cell));
        if (lineTracks.isEmpty()) {
            clearPlannedLine();
            return;
        }
        lineTrack = 0;
        lineCells = lineTracks.getFirst().vertices();
        lookCells.clear();
        lookCells.addAll(HunterLineVisits.cells(lineTracks));
        lineHeading = heading;
        lineText = text;
        measure.reset();
        if (origin == HunterLineOrigin.SELECTION) measure.begin(HunterCell.key((int) Math.floor(player.x() / 16 * toArrival), (int) Math.floor(player.z() / 16 * toArrival)));
        coverage.planned(runtime.world().server());
    }

    public List<HunterLineTrack> plannedTracks() {
        settlePlanning();
        return detour.held() ? detour.keptTracks() : lineTracks;
    }

    public Long lineStart() { return measure.start(); }

    public long seenCount() { return lineActive() ? coverage.seenCount() : 0; }

    public Set<Long> seenCells() { return lineActive() ? coverage.seen() : null; }

    public long coverageGeneration() { return coverage.generation(); }

    public Set<Long> freshSeenCells() { return lineActive() ? coverage.takeFresh() : Set.of(); }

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
        openOrdered(x, z);
    }

    private void openOrdered(double x, double z) {
        cancelOpening();
        List<HunterLineTrack> basis = lineTracks;
        HunterDimension dimension = session.dimension();
        int view = player.viewDistance();
        boolean selection = lineOrigin == HunterLineOrigin.SELECTION;
        opening = HunterSelectionPlanner.submit(HunterSelectionPlanner.Lane.FLIGHT, () -> {
            if (!selection) return new Opening(basis, HunterLineCoverage.frameOf(basis, List.of()), dimension, x, z, null);
            List<HunterLineTrack> planned = HunterLineCut.atClosest(basis, x, z, view);
            long started = System.nanoTime();
            List<HunterLineTrack> ordered = HunterLineOrder.of(planned, x, z);
            String described = HunterLineOrder.describe(ordered, planned, new HunterGroundPoint(x, z), (System.nanoTime() - started) / 1_000_000);
            return new Opening(ordered, HunterLineCoverage.frameOf(ordered, List.of()), dimension, x, z, described);
        });
    }

    private void settleOpening() {
        if (opening == null || !opening.done()) return;
        HunterSelectionPlanner.Job<Opening> finished = opening;
        opening = null;
        Opening result;
        try {
            result = finished.join();
        } catch (RuntimeException failure) {
            runtime.log("LINE_BEGIN_FAILED reason=" + failure);
            clearPlannedLine();
            return;
        }
        if (result.dimension() != session.dimension()) {
            runtime.log("LINE_BEGIN_DISCARDED reason=the dimension changed while the line was cut");
            clearPlannedLine();
            return;
        }
        if (result.described() != null) runtime.log(result.described());
        lineTracks = result.ordered();
        lineTrack = 0;
        lineCells = lineTracks.getFirst().vertices();
        coverage.begin(runtime.world().server(), result.frame());
        openLine(result.x(), result.z());
    }

    private void openLine(double x, double z) {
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
        arrivedNormally = true;
        stepLine();
    }

    private void stepLine() {
        examiner.leaving(lineTracks, lineTrack, lineIndex, arrivedNormally, position.grid());
        arrivedNormally = false;
        lineIndex = HunterLineVisits.advance(lineTracks, lineTrack, lineIndex, runtime::log);
        aimAtVertex();
    }

    private void aimAtVertex() {
        failedTrack = -1;
        skipForbiddenAndSeenVertices();
        while (lineIndex >= lineCells.size()) {
            coverage.endTrack(lineTrack, runtime::log);
            if (lineTrack + 1 >= lineTracks.size()) {
                finishLine(Finish.FLOWN);
                return;
            }
            enterTrack(lineTrack + 1);
            skipSeenTracks();
            skipForbiddenAndSeenVertices();
        }
        long vertex = lineCells.get(lineIndex);
        measure.noteTarget();
        search.noteTarget(new HunterSearchTarget(HunterSearchTarget.Kind.USER_LINE, session.dimension(), HunterCell.x(vertex),
            HunterCell.z(vertex), "line:" + lineTrack + ":" + lineIndex, List.of("line")));
        runtime.log("LINE_VERTEX track=" + (lineTrack + 1) + "/" + lineTracks.size() + " index=" + lineIndex + " of=" + lineCells.size());
    }

    private void skipForbiddenAndSeenVertices() {
        do skipForbiddenVertices(); while (skipSeenVertices());
    }

    private boolean skipSeenVertices() {
        if (session.dimension() != HunterDimension.OVERWORLD || lineIndex < 0) return false;
        int from = lineIndex;
        while (lineIndex < lineCells.size() && seenVertex(lineIndex)) lineIndex++;
        if (lineIndex == from) return false;
        List<HunterRouteKind> kinds = lineTracks.get(lineTrack).kinds();
        runtime.log("LINE_VERTEX_SEEN from=" + from + " to=" + lineIndex + " kindFrom=" + kinds.get(from) + " kindTo=" + (lineIndex < kinds.size() ? kinds.get(lineIndex) : "END"));
        return true;
    }

    private boolean lookPoint(long cell) {
        for (long look : lookCells) if (Math.abs(HunterCell.x(look) - HunterCell.x(cell)) <= 1 && Math.abs(HunterCell.z(look) - HunterCell.z(cell)) <= 1) return true;
        return false;
    }

    private boolean seenVertex(int index) {
        long cell = lineCells.get(index);
        return !lookPoint(cell) && !exams.pending(cell) && !navigation.trailExclusions().forbidden(cell) && coverage.seenAround(lineTrack, cell, player.viewDistance());
    }

    private void skipForbiddenVertices() {
        while (lineIndex < lineCells.size()) {
            if (lineTracks.get(lineTrack).kinds().get(lineIndex) == HunterRouteKind.BYPASSED) lineIndex++;
            else if (navigation.trailExclusions().forbidden(lineCells.get(lineIndex))) {
                runtime.log("LINE_SKIP reason=forbidden vertex=" + lineIndex);
                lineIndex = examiner.skippedAsForbidden(lineTracks, lineTrack, lineIndex);
            } else return;
        }
    }

    private void skipSeenTracks() {
        while (lineIndex < lineCells.size() && coverage.remaining(lineTrack) == 0 && exams.firstPending(lineCells, 0) == lineCells.size()) {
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
            lineHeading, lineText, false, 0, lineOrigin == HunterLineOrigin.SELECTION);
        return selectionCrossing && linePlanned() ? new HunterLineState(session.dimension(), lineTracks, List.of(), 0, 0, lineHeading,
            lineText, true, crossCell, true) : null;
    }

    public void restoreLine(HunterLineState saved, CrossOrder crossOrder) {
        if (saved == null) return;
        String reason = HunterLineResume.lost(saved, session.dimension(), lineActive());
        if (reason == null && saved.pending()) reason = HunterLineResume.pendingCrossing(saved, session.dimension(), crossOrder);
        if (reason == null && saved.pending()) {
            HunterLineResume.pendingResumed(runtime, saved);
            return;
        }
        if (reason != null) {
            HunterLineResume.lost(runtime, reason);
            examiner.lineEnded();
            return;
        }
        install(saved, search.state());
        lineIndex = saved.vertex() - 1;
        HunterLineResume.announce(runtime, lineTracks.size(), lineTrack, saved.vertex(), returnZones());
        advanceLine();
    }

    void resumeKept(HunterLineState saved, HunterSearchState searchToKeep) {
        install(saved, searchToKeep);
        lineIndex = saved.vertex();
        skipsInRow = 0;
        aimAtVertex();
    }

    String returnZones() { return HunterLineReturn.describe(passageZones); }

    private void install(HunterLineState saved, HunterSearchState searchToKeep) {
        List<HunterLineTrack> tracks = saved.tracks();
        List<Long> cells = tracks.get(saved.track()).vertices();
        cancelOpening();
        coverage.restore(tracks, saved.covered());
        measure.follow(tracks);
        measure.resume(tracks, saved.track(), saved.vertex());
        beginLineTrails();
        lineDimension = saved.dimension();
        lineTracks = tracks;
        lookCells.clear();
        lookCells.addAll(HunterLineVisits.cells(tracks));
        lineTrack = saved.track();
        lineCells = cells;
        lineHeading = saved.heading();
        lineText = saved.text();
        lineOrigin = saved.selection() ? HunterLineOrigin.SELECTION : HunterLineOrigin.SINGLE;
        search.end("LINE_RESUME");
        search.begin(new HunterSearchRequest(session.dimension(), runState.clockTick(), HunterSearchRequest.Reason.USER_LINE));
        examiner.resumed(tracks, saved.track(), saved.vertex());
        lineSnapshot = searchToKeep;
    }

    HunterLineState detach() {
        HunterLineState saved = lineState(false, 0);
        lineSnapshot = null;
        clearPlannedLine();
        return saved;
    }

    public void skipLineVertex(String reason, int attempt) {
        runtime.log("LINE_SKIP reason=" + reason + " attempt=" + attempt + " vertex=" + lineIndex);
        failedTrack = -1;
        int skipped = skipsInRow + (exams.botVisitAt(lineCells, lineIndex) ? 0 : 1);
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
        if (coverage.remaining(lineTrack) == 0 && exams.firstPending(lineCells, lineIndex) != lineIndex) {
            skipSection();
        }
    }

    private void skipSection() {
        runtime.log("LINE_SECTION_SEEN " + (lineTrack + 1) + "/" + lineTracks.size() + " id=" + lineTracks.get(lineTrack).id() + " every reachable cell is already seen");
        skipped.putIfAbsent(lineTrack, Math.max(0, lineIndex));
        lineIndex = exams.firstPending(lineCells, lineIndex) - 1;
        stepLine();
    }

    public int skippedCount() { return skipped.size(); }

    public List<HunterLineTrack> drawnTracks() { return HunterLineTracks.drawn(detour.held() ? detour.keptTracks() : lineTracks, skipped); }

    public void logMeasureAtStop() {
        if (lineActive()) measure.log(lineTracks, coverage, runtime::log);
    }

    public void retrack(HunterLineVisits.Edit edit) {
        Long aimed = lineIndex >= 0 && lineIndex < lineCells.size() ? lineCells.get(lineIndex) : null;
        List<Long> before = HunterLineVisits.cells(lineTracks);
        List<HunterRouteKind> kindsBefore = lineTracks.get(lineTrack).kinds();
        lineTracks = edit.apply(lineTracks, lineTrack, Math.max(0, lineIndex));
        for (long visit : HunterLineVisits.cells(lineTracks)) if (!before.contains(visit)) lookCells.add(visit);
        lineCells = lineTracks.get(lineTrack).vertices();
        measure.follow(lineTracks);
        coverage.follow(lineTracks);
        lineIndex = Math.min(lineIndex, restoredFrom(kindsBefore, lineTracks.get(lineTrack).kinds()));
        boolean stillAimed = lineIndex < lineCells.size() && aimed != null && aimed.equals(lineCells.get(lineIndex));
        if (aimed != null && !stillAimed) aimAtVertex();
    }

    private int restoredFrom(List<HunterRouteKind> before, List<HunterRouteKind> after) {
        for (int at = 0; at < Math.min(lineIndex, Math.min(before.size(), after.size())); at++) {
            if (before.get(at) == HunterRouteKind.BYPASSED && after.get(at) != HunterRouteKind.BYPASSED) return at;
        }
        return lineIndex;
    }

    public void cancelLine() {
        if (lineActive()) finishLine(Finish.CANCELLED);
    }

    public void abandonLine(String why) { endLine(why, sideEnd()); }

    private HunterSideEnd sideEnd() { return HunterSideEnd.at(lineOrigin, false); }

    private HunterSideEnd sideEndWhenFlown() { return HunterSideEnd.at(lineOrigin, true); }

    private void endLine(String why, HunterSideEnd sideEnd) {
        dropLine(why, sideEnd);
        orderEnd.done(why, "cross here: line ended: " + why);
        if (sideEnd == HunterSideEnd.END_AND_RETURN) orderEnd.clearSelection("line-gave-up");
    }

    void dropLine(String why, HunterSideEnd sideEnd) {
        observeLineTrails();
        end.report(new HunterLineEnd.Closing(lineTracks, lineDimension, sideEnd, why, lineTrailsSeen()));
        HunterSearchState saved = lineSnapshot;
        lineSnapshot = null;
        search.end(why);
        boolean otherDimension = saved.request() != null && saved.request().dimension() != session.dimension();
        search.restore(otherDimension ? new HunterSearchState(null, null, saved.islands()) : saved);
        examiner.lineEnded();
        clearPlannedLine();
    }

    private void finishLine(Finish finish) {
        boolean selection = lineOrigin == HunterLineOrigin.SELECTION;
        double cap = HunterLineTracks.arrivalHeading(lineCells, lineIndex, lineHeading);
        dropLine(finish.reason, finish == Finish.FLOWN ? sideEndWhenFlown() : sideEnd());
        if (!selection && finish != Finish.FLOWN) branchControl.beginArrivalAcquisition(cap);
        orderEnd.done(finish.text, "cross here: " + finish.text);
        if (finish == Finish.FLOWN && selection) orderEnd.clearSelection("line-flown");
    }

    public List<Long> lineCells() { return lineCells; }

    public int lineIndex() { return lineIndex; }

    public HunterLineDetour detour() { return detour; }
    void keptLineLostElsewhere(String why) { end.endUserCrossingStay(why); examiner.lineEnded(); }

    void closeLostOrder(String why, boolean selection) {
        orderEnd.done(why, "cross here: kept line lost: " + why);
        if (selection) orderEnd.clearSelection("kept-line-lost");
    }
    public boolean held() { return lineActive() || detour.held(); }
    double heading() { return lineHeading; }

    int trackIndex() { return lineTrack; }

    public HunterPortalExams portalExams() { return exams; }

    public HunterSearchState lineSnapshot() { return lineSnapshot; }

    public String lineText() { return lineText; }

    public void noteLineText(String value) { lineText = value; }



    public void beginLineTrails() { lineTrails.begin(HunterCell.key(navigation.x(), navigation.z())); }
    public int lineTrailsSeen() { return lineTrails.count(); }
    public void observeLineTrails() {
        if (!lineActive() || runtime.world().dimension() != session.dimension()) return;
        position.refreshGrid();
        if (position.grid() == null || lineCells().size() < 2) return;
        end.observePortals(position.grid(), runState.clockTick());
        examiner.observe(position.grid(), runState.clockTick());
        long started = System.nanoTime();
        try {
            crossing.decide(position.grid(), lineTrails.observe(position.grid(), session.dimension(), lineCells(), lineCells().get(Math.clamp(lineIndex(), 0, lineCells().size() - 1)),
                HunterCell.key(navigation.x(), navigation.z()), HunterTrailFronts.radius(position.grid(), player.viewDistance()), settings.decimal("crossing-angle")));
        } finally { runState.noteTiming(HunterMeasurements::lineTrails, System.nanoTime() - started); }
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
        this.orderEnd = new HunterLineOrderEnd(runtime);
        this.detour = new HunterLineDetour(this, search, runtime, session);
        HunterPortalJudge judge = new HunterPortalJudge(navigation, settings);
        this.crossing = new HunterTrailCrossing(this, judge, detour, runtime, settings);
        this.examiner = new HunterPortalExaminer(this, end, exams, judge, detour, runtime, settings, player, cell -> navigation.trailExclusions().forbidden(cell));
    }

}
