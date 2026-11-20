package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.search.HunterSearchSlots;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchControl;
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
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.util.math.BlockPos;

public final class HunterLineRun {
    private final HunterBranchControl branchControl;
    private final HunterLineTrails lineTrails;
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
    private boolean lineFromStart;


    public boolean lineActive() { return lineSnapshot != null; }

    public boolean linePlanned() { return !lineCells.isEmpty(); }

    public void planLine(String id, List<Long> cells, HunterDimension from, double heading, long click) {
        List<Long> oriented = new ArrayList<>(cells);
        int near = nearestIndex(oriented, click);
        long before = oriented.get(Math.max(0, near - 1)), after = oriented.get(Math.min(oriented.size() - 1, near + 1));
        if (Math.cos(Math.atan2(HunterCell.z(after) - HunterCell.z(before), HunterCell.x(after) - HunterCell.x(before)) - heading) < 0) java.util.Collections.reverse(oriented);
        oriented = new ArrayList<>(oriented.subList(nearestIndex(oriented, click), oriented.size()));
        HunterLineTrack track = HunterLineTracks.of(id, oriented, from, this.settings.decimal("air-arrival-blocks") / 16);
        planTracks(List.of(track), heading, "line: " + Math.round(HunterPolyline.length(track.vertices())) + " chunks, other half not flown", false);
    }

    public void planTracks(List<HunterLineTrack> tracks, double heading, String text, boolean fromStart) {
        lineFromStart = fromStart;
        lineTracks = List.copyOf(tracks);
        lineTrack = 0;
        lineCells = lineTracks.getFirst().vertices();
        lineHeading = heading;
        lineText = text;
        coverage.begin(this.runtime.world().server(), lineTracks);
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
        double x = this.player.x() / 16;
        double z = this.player.z() / 16;
        int start = 0;
        for (int at = 1; !lineFromStart && at < lineCells.size(); at++) {
            if (Math.hypot(HunterCell.x(lineCells.get(at)) - x, HunterCell.z(lineCells.get(at)) - z) < Math.hypot(HunterCell.x(lineCells.get(start)) - x,
                HunterCell.z(lineCells.get(start)) - z)) start = at;
        }
        while (lineStartBehind(start, x, z)) start++;
        lineSnapshot = this.search.state();
        this.beginLineTrails();
        this.search.begin(new HunterSearchRequest(this.session.dimension(), this.runState.clockTick(), HunterSearchRequest.Reason.USER_LINE));
        lineIndex = start - 1;
        this.runtime.log("LINE_BEGIN vertices=" + lineCells.size() + " start=" + start);
        advanceLine();
    }

    public void advanceLine() {
        coverage.mark(lineTrack, this::chunkLoaded);
        lineIndex++;
        failedTrack = -1;
        skipForbiddenVertices();
        while (lineIndex >= lineCells.size()) {
            coverage.endTrack(lineTrack, this::cellAnalysed, this.runtime::log);
            if (lineTrack + 1 >= lineTracks.size()) {
                finishLine("done: line flown");
                return;
            }
            enterTrack(lineTrack + 1);
            skipForbiddenVertices();
        }
        long vertex = lineCells.get(lineIndex);
        this.search.noteTarget(new HunterSearchTarget(HunterSearchTarget.Kind.USER_LINE, this.session.dimension(), HunterCell.x(vertex),
            HunterCell.z(vertex), "line:" + lineTrack + ":" + lineIndex, List.of("line")));
        this.runtime.log("LINE_VERTEX track=" + (lineTrack + 1) + "/" + lineTracks.size() + " index=" + lineIndex + " of=" + lineCells.size());
    }

    private void skipForbiddenVertices() {
        while (lineIndex < lineCells.size() && this.navigation.trailExclusions().forbidden(lineCells.get(lineIndex))) {
            this.runtime.log("LINE_SKIP reason=forbidden vertex=" + lineIndex);
            lineIndex++;
        }
    }

    private void enterTrack(int track) {
        lineTrack = track;
        lineCells = lineTracks.get(track).vertices();
        lineIndex = 0;
        this.runtime.log("LINE_TRACK " + (track + 1) + "/" + lineTracks.size() + " id=" + lineTracks.get(track).id());
    }

    private boolean cellAnalysed(long cell) {
        HunterGrid grid = this.runtime.regions().grid();
        return grid != null && grid.cell(HunterCell.x(cell), HunterCell.z(cell)) != null;
    }

    private boolean chunkLoaded(long cell) {
        return this.player.loaded(new BlockPos(HunterCell.x(cell) * 16 + 8, 0, HunterCell.z(cell) * 16 + 8));
    }

    public HunterLineState lineState(boolean selectionCrossing, long crossCell) {
        if (lineActive()) return new HunterLineState(this.session.dimension(), lineTracks, coverage.snapshot(), lineTrack, Math.max(0, lineIndex),
            lineHeading, lineText, false, 0);
        return selectionCrossing && linePlanned() ? new HunterLineState(this.session.dimension(), lineTracks, List.of(), 0, 0, lineHeading,
            lineText, true, crossCell) : null;
    }

    private String resumePendingCrossing(HunterLineState saved, CrossOrder crossOrder) {
        try {
            return crossOrder.apply(new HunterMapOrders.Order(HunterMapOrders.Kind.CROSS_SELECTION, List.of(saved.tracks().getFirst().id()),
                this.session.dimension(), saved.cell()), saved.tracks(), saved.text());
        } catch (RuntimeException ex) { return "map not ready: " + java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName()); }
    }

    public void restoreLine(HunterLineState saved, CrossOrder crossOrder) {
        if (saved == null) return;
        String reason;
        if (saved.invalid() != null) {
            reason = saved.invalid();
        } else {
            if (saved.dimension() != this.session.dimension()) {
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
            this.runtime.log("LINE_PENDING_RESUMED tracks=" + saved.tracks().size());
            HunterMapOrders.go(this.runtime.world().server(), "selection resumed: waiting to cross", true);
            return;
        }
        if (reason != null) {
            this.runtime.log("LINE_LOST reason=" + reason);
            HunterMapOrders.go(this.runtime.world().server(), "selection lost: " + reason, false);
            return;
        }
        lineTracks = saved.tracks();
        lineTrack = saved.track();
        lineCells = lineTracks.get(lineTrack).vertices();
        lineHeading = saved.heading();
        lineText = saved.text();
        coverage.restore(lineTracks, saved.covered());
        lineSnapshot = this.search.state();
        this.beginLineTrails();
        this.search.begin(new HunterSearchRequest(this.session.dimension(), this.runState.clockTick(), HunterSearchRequest.Reason.USER_LINE));
        lineIndex = saved.vertex() - 1;
        this.runtime.log("LINE_RESUMED track=" + (lineTrack + 1) + "/" + lineTracks.size() + " vertex=" + saved.vertex());
        HunterMapOrders.go(this.runtime.world().server(), "selection resumed " + (lineTrack + 1) + "/" + lineTracks.size(), true);
        advanceLine();
    }

    public void skipLineVertex(String reason, int attempt) {
        this.runtime.log("LINE_SKIP reason=" + reason + " attempt=" + attempt + " vertex=" + lineIndex);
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
        this.runtime.log("LINE_RETRY reason=" + reason + " attempt=1 vertex=" + lineIndex);
        long vertex = lineCells.get(lineIndex);
        this.search.noteTarget(new HunterSearchTarget(HunterSearchTarget.Kind.USER_LINE, this.session.dimension(), HunterCell.x(vertex),
            HunterCell.z(vertex), "line:" + lineTrack + ":" + lineIndex, List.of("line")));
    }

    public void markLineCoverage() {
        if (!lineActive() || this.runState.clockTick() - coverageMarkedAt < HunterPilotCourse.PASS_TICKS) return;
        coverageMarkedAt = this.runState.clockTick();
        coverage.markNear(lineTrack, this.player.x() / 16, this.player.z() / 16, this.player.viewDistance(), this::chunkLoaded);
    }

    public void cancelLine() {
        if (lineActive()) finishLine("line cancelled");
    }

    public void abandonLine(String why) {
        dropLine(why);
        HunterMapOrders.go(this.runtime.world().server(), "cross here: line ended: " + why, false);
    }

    void dropLine(String why) {
        this.observeLineTrails();
        this.runtime.log("LINE_END trailsSeen=" + this.lineTrailsSeen() + " reason=" + why);
        coverage.report(this.runtime.world().server(), this.runtime::log);
        HunterSearchState saved = lineSnapshot;
        lineSnapshot = null;
        this.search.end(why);
        boolean otherDimension = saved.request() != null && saved.request().dimension() != this.session.dimension();
        this.search.restore(otherDimension ? new HunterSearchState(null, null, null, saved.islands()) : saved);
        clearPlannedLine();
    }

    private void finishLine(String text) {
        int to = Math.min(lineIndex, lineCells.size() - 1);
        int from = Math.max(0, to - 1);
        double cap = to > from ? Math.atan2(HunterCell.z(lineCells.get(to)) - HunterCell.z(lineCells.get(from)),
            HunterCell.x(lineCells.get(to)) - HunterCell.x(lineCells.get(from))) : lineHeading;
        dropLine(text.startsWith("done") ? "LINE_FLOWN" : "LINE_CANCELLED");
        this.branchControl.beginArrivalAcquisition(cap);
        HunterMapOrders.go(this.runtime.world().server(), "cross here: " + text, false);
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


    public void beginLineTrails() { lineTrails.begin(HunterCell.key(this.navigation.x(), this.navigation.z())); }
    public int lineTrailsSeen() { return lineTrails.count(); }
    public void observeLineTrails() {
        if (!this.lineActive() || this.runtime.world().dimension() != this.session.dimension()) return;
        position.refreshGrid();
        if (position.grid() == null || this.lineCells().size() < 2) return;
        long started = System.nanoTime();
        try {
            lineTrails.observe(position.grid(), this.session.dimension(), this.lineCells(),
                this.lineCells().get(Math.clamp(this.lineIndex(), 0, this.lineCells().size() - 1)),
                HunterCell.key(this.navigation.x(), this.navigation.z()), HunterTrailFronts.radius(position.grid(), this.player.viewDistance()),
                    this.settings.decimal("crossing-angle"));
        } finally {
            this.runState.noteTiming(HunterMeasurements::lineTrails, System.nanoTime() - started);
        }
    }


    public HunterLineRun(HunterBranchControl branchControl, HunterLineTrails lineTrails, HunterPilotPosition position,
                         HunterNavigation navigation, HunterRouteSession session, HunterRunState runState, HunterSearchSlots search,
                         HunterPlayerView player, HunterSettings settings, HunterRouteRuntime runtime) {
        this.branchControl = branchControl;
        this.lineTrails = lineTrails;
        this.position = position;
        this.navigation = navigation;
        this.session = session;
        this.runState = runState;
        this.search = search;
        this.player = player;
        this.settings = settings;
        this.runtime = runtime;
    }

}
