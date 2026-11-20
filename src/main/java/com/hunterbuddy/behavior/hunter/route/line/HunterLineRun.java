package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailFronts;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterMeasurements;
import com.hunterbuddy.behavior.hunter.route.pilot.HunterPilotPosition;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterLineTrails;
import com.hunterbuddy.behavior.hunter.route.pilot.HunterPilotCourse;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.search.HunterSearchRequest;
import com.hunterbuddy.behavior.hunter.search.HunterSearchState;
import com.hunterbuddy.behavior.hunter.search.HunterSearchTarget;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.util.math.BlockPos;

public final class HunterLineRun {
    @FunctionalInterface
    public interface CrossOrder {
        String apply(HunterMapOrders.Order order, List<HunterLineTrack> tracks, String text);
    }

    private final HunterRoute route;
    private final HunterLineTrails lineTrails;
    private final HunterPilotPosition position;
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
    private boolean lineFromStart;

    public HunterLineRun(HunterRoute route, HunterLineTrails lineTrails, HunterPilotPosition position) { this.route = route; this.lineTrails = lineTrails; this.position = position; }

    public boolean lineActive() { return lineSnapshot != null; }

    public boolean linePlanned() { return !lineCells.isEmpty(); }

    public void planLine(String id, List<Long> cells, HunterDimension from, double heading, long click) {
        List<Long> oriented = new ArrayList<>(cells);
        int near = nearestIndex(oriented, click);
        long before = oriented.get(Math.max(0, near - 1)), after = oriented.get(Math.min(oriented.size() - 1, near + 1));
        if (Math.cos(Math.atan2(HunterCell.z(after) - HunterCell.z(before), HunterCell.x(after) - HunterCell.x(before)) - heading) < 0) java.util.Collections.reverse(oriented);
        oriented = new ArrayList<>(oriented.subList(nearestIndex(oriented, click), oriented.size()));
        HunterLineTrack track = HunterLineTracks.of(id, oriented, from, route.settings().decimal("air-arrival-blocks") / 16);
        planTracks(List.of(track), heading, "line: " + Math.round(HunterPolyline.length(track.vertices())) + " chunks, other half not flown", false);
    }

    public void planTracks(List<HunterLineTrack> tracks, double heading, String text, boolean fromStart) {
        lineFromStart = fromStart;
        lineTracks = List.copyOf(tracks);
        lineTrack = 0;
        lineCells = lineTracks.getFirst().vertices();
        lineHeading = heading;
        lineText = text;
        coverage.begin(route.runtime().world().server(), lineTracks);
    }

    private static int nearestIndex(List<Long> cells, long target) {
        int best = 0;
        for (int at = 1; at < cells.size(); at++) {
            if (Math.hypot(HunterCell.x(cells.get(at)) - HunterCell.x(target), HunterCell.z(cells.get(at)) - HunterCell.z(target))
                < Math.hypot(HunterCell.x(cells.get(best)) - HunterCell.x(target), HunterCell.z(cells.get(best)) - HunterCell.z(target))) best = at;
        }
        return best;
    }

    public void clearPlannedLine() {
        lineTracks = List.of();
        lineTrack = 0;
        lineCells = List.of();
        lineText = "";
        lineFromStart = false;
    }

    public void beginLine() {
        double x = route.player().x() / 16;
        double z = route.player().z() / 16;
        int start = 0;
        for (int at = 1; !lineFromStart && at < lineCells.size(); at++) {
            if (Math.hypot(HunterCell.x(lineCells.get(at)) - x, HunterCell.z(lineCells.get(at)) - z) < Math.hypot(HunterCell.x(lineCells.get(start)) - x,
                HunterCell.z(lineCells.get(start)) - z)) start = at;
        }
        while (lineStartBehind(start, x, z)) start++;
        lineSnapshot = route.search().state();
        route.lineRun().beginLineTrails();
        route.search().begin(new HunterSearchRequest(route.session().dimension(), route.runState().clockTick(), HunterSearchRequest.Reason.USER_LINE));
        lineIndex = start - 1;
        route.runtime().log("LINE_BEGIN vertices=" + lineCells.size() + " start=" + start);
        advanceLine();
    }

    public void advanceLine() {
        coverage.mark(lineTrack, this::chunkLoaded);
        lineIndex++;
        failedTrack = -1;
        skipForbiddenVertices();
        while (lineIndex >= lineCells.size()) {
            coverage.endTrack(lineTrack, this::cellAnalysed, route.runtime()::log);
            if (lineTrack + 1 >= lineTracks.size()) {
                finishLine("done: line flown");
                return;
            }
            enterTrack(lineTrack + 1);
            skipForbiddenVertices();
        }
        long vertex = lineCells.get(lineIndex);
        route.search().noteTarget(new HunterSearchTarget(HunterSearchTarget.Kind.USER_LINE, route.session().dimension(), HunterCell.x(vertex),
            HunterCell.z(vertex), "line:" + lineTrack + ":" + lineIndex, List.of("line")));
        route.runtime().log("LINE_VERTEX track=" + (lineTrack + 1) + "/" + lineTracks.size() + " index=" + lineIndex + " of=" + lineCells.size());
    }

    private void skipForbiddenVertices() {
        while (lineIndex < lineCells.size() && route.navigation().trailExclusions().forbidden(lineCells.get(lineIndex))) {
            route.runtime().log("LINE_SKIP reason=forbidden vertex=" + lineIndex);
            lineIndex++;
        }
    }

    private void enterTrack(int track) {
        lineTrack = track;
        lineCells = lineTracks.get(track).vertices();
        lineIndex = 0;
        route.runtime().log("LINE_TRACK " + (track + 1) + "/" + lineTracks.size() + " id=" + lineTracks.get(track).id());
    }

    private boolean cellAnalysed(long cell) {
        HunterGrid grid = route.runtime().regions().grid();
        return grid != null && grid.cell(HunterCell.x(cell), HunterCell.z(cell)) != null;
    }

    private boolean chunkLoaded(long cell) {
        return route.player().loaded(new BlockPos(HunterCell.x(cell) * 16 + 8, 0, HunterCell.z(cell) * 16 + 8));
    }

    public HunterLineState lineState(boolean selectionCrossing, long crossCell) {
        if (lineActive()) return new HunterLineState(route.session().dimension(), lineTracks, coverage.snapshot(), lineTrack, Math.max(0, lineIndex),
            lineHeading, lineText, false, 0);
        return selectionCrossing && linePlanned() ? new HunterLineState(route.session().dimension(), lineTracks, List.of(), 0, 0, lineHeading,
            lineText, true, crossCell) : null;
    }

    private String resumePendingCrossing(HunterLineState saved, CrossOrder crossOrder) {
        try {
            return crossOrder.apply(new HunterMapOrders.Order(HunterMapOrders.Kind.CROSS_SELECTION, List.of(saved.tracks().getFirst().id()),
                route.session().dimension(), saved.cell()), saved.tracks(), saved.text());
        } catch (RuntimeException ex) { return "map not ready: " + java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName()); }
    }

    public void restoreLine(HunterLineState saved, CrossOrder crossOrder) {
        if (saved == null) return;
        String reason;
        if (saved.invalid() != null) {
            reason = saved.invalid();
        } else {
            if (saved.dimension() != route.session().dimension()) {
                reason = "other dimension";
            } else {
                if (lineActive()) {
                    reason = "line already active";
                } else {
                    reason = null;
                }
            }
        }
        if (reason == null && saved.pending()) reason = resumePendingCrossing(saved, crossOrder);
        if (reason == null && saved.pending()) {
            route.runtime().log("LINE_PENDING_RESUMED tracks=" + saved.tracks().size());
            HunterMapOrders.go(route.runtime().world().server(), "selection resumed: waiting to cross", true);
            return;
        }
        if (reason != null) {
            route.runtime().log("LINE_LOST reason=" + reason);
            HunterMapOrders.go(route.runtime().world().server(), "selection lost: " + reason, false);
            return;
        }
        lineTracks = saved.tracks();
        lineTrack = saved.track();
        lineCells = lineTracks.get(lineTrack).vertices();
        lineHeading = saved.heading();
        lineText = saved.text();
        coverage.restore(lineTracks, saved.covered());
        lineSnapshot = route.search().state();
        route.lineRun().beginLineTrails();
        route.search().begin(new HunterSearchRequest(route.session().dimension(), route.runState().clockTick(), HunterSearchRequest.Reason.USER_LINE));
        lineIndex = saved.vertex() - 1;
        route.runtime().log("LINE_RESUMED track=" + (lineTrack + 1) + "/" + lineTracks.size() + " vertex=" + saved.vertex());
        HunterMapOrders.go(route.runtime().world().server(), "selection resumed " + (lineTrack + 1) + "/" + lineTracks.size(), true);
        advanceLine();
    }

    public void skipLineVertex(String reason, int attempt) {
        route.runtime().log("LINE_SKIP reason=" + reason + " attempt=" + attempt + " vertex=" + lineIndex);
        failedTrack = -1;
        advanceLine();
    }

    public void failLineVertex(String reason) {
        if (failedTrack == lineTrack && failedIndex == lineIndex) {
            skipLineVertex(reason, 2);
            return;
        }
        failedTrack = lineTrack;
        failedIndex = lineIndex;
        route.runtime().log("LINE_RETRY reason=" + reason + " attempt=1 vertex=" + lineIndex);
        long vertex = lineCells.get(lineIndex);
        route.search().noteTarget(new HunterSearchTarget(HunterSearchTarget.Kind.USER_LINE, route.session().dimension(), HunterCell.x(vertex),
            HunterCell.z(vertex), "line:" + lineTrack + ":" + lineIndex, List.of("line")));
    }

    public void markLineCoverage() {
        if (!lineActive() || route.runState().clockTick() - coverageMarkedAt < HunterPilotCourse.PASS_TICKS) return;
        coverageMarkedAt = route.runState().clockTick();
        coverage.markNear(lineTrack, route.player().x() / 16, route.player().z() / 16, route.player().viewDistance(), this::chunkLoaded);
    }

    public void cancelLine() {
        if (lineActive()) finishLine("line cancelled");
    }

    public void abandonLine(String why) {
        dropLine(why);
        HunterMapOrders.go(route.runtime().world().server(), "cross here: line ended: " + why, false);
    }

    void dropLine(String why) {
        route.lineRun().observeLineTrails();
        route.runtime().log("LINE_END trailsSeen=" + route.lineRun().lineTrailsSeen() + " reason=" + why);
        coverage.report(route.runtime().world().server(), route.runtime()::log);
        HunterSearchState saved = lineSnapshot;
        lineSnapshot = null;
        route.search().end(why);
        boolean otherDimension = saved.request() != null && saved.request().dimension() != route.session().dimension();
        route.search().restore(otherDimension ? new HunterSearchState(null, null, null, saved.islands()) : saved);
        clearPlannedLine();
    }

    private void finishLine(String text) {
        int to = Math.min(lineIndex, lineCells.size() - 1);
        int from = Math.max(0, to - 1);
        double cap = to > from ? Math.atan2(HunterCell.z(lineCells.get(to)) - HunterCell.z(lineCells.get(from)),
            HunterCell.x(lineCells.get(to)) - HunterCell.x(lineCells.get(from))) : lineHeading;
        dropLine(text.startsWith("done") ? "LINE_FLOWN" : "LINE_CANCELLED");
        route.branchControl().beginArrivalAcquisition(cap);
        HunterMapOrders.go(route.runtime().world().server(), "cross here: " + text, false);
    }

    public List<Long> lineCells() { return lineCells; }

    public int lineIndex() { return lineIndex; }

    public HunterSearchState lineSnapshot() { return lineSnapshot; }

    public String lineText() { return lineText; }

    public void noteLineText(String value) { lineText = value; }

    private boolean lineStartBehind(int start, double x, double z) {
        return (!lineFromStart && start < lineCells.size() - 1 && Math.cos(Math.atan2(HunterCell.z(lineCells.get(start)) - z,
            HunterCell.x(lineCells.get(start)) - x) - lineHeading) < 0);
    }


    public void beginLineTrails() { lineTrails.begin(HunterCell.key(route.navigation().x(), route.navigation().z())); }
    public int lineTrailsSeen() { return lineTrails.count(); }
    public void observeLineTrails() {
        if (!route.lineRun().lineActive() || route.runtime().world().dimension() != route.session().dimension()) return;
        position.refreshGrid();
        if (position.grid() == null || route.lineRun().lineCells().size() < 2) return;
        long started = System.nanoTime();
        try {
            lineTrails.observe(position.grid(), route.session().dimension(), route.lineRun().lineCells(),
                route.lineRun().lineCells().get(Math.clamp(route.lineRun().lineIndex(), 0, route.lineRun().lineCells().size() - 1)),
                HunterCell.key(route.navigation().x(), route.navigation().z()), HunterTrailFronts.radius(position.grid(), route.player().viewDistance()),
                    route.settings().decimal("crossing-angle"));
        } finally {
            route.runState().noteTiming(HunterMeasurements::lineTrails, System.nanoTime() - started);
        }
    }

}
