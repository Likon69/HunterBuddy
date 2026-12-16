package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.hunter.journal.trace.HunterDiagnostics;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchRun;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionRun;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.following.HunterFollowGoal;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterFrontChosen;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterGoalSource;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterMeasurements;
import com.hunterbuddy.behavior.hunter.route.orders.HunterPilotOrders;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontTerrain;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailFronts;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class HunterPilotCandidates {
    private static final int PAUSE_FACTOR = 10;

    static final int PAUSE_CAP_TICKS = 40;

    private static final long TICK_NANOS = 50_000_000L;

    private final HunterPilotPosition position;
    private final HunterPilotCourse courseRun;
    private final HunterPilotGoals goalsRun;
    private final HunterPilotExits exitsRun;
    private final HunterPilotOrders orders;
    private final HunterRunState runState;
    private final HunterNavigation navigation;
    private final HunterRouteRuntime runtime;
    private final HunterSelectionRun selection;
    private final HunterPlayerView player;
    private final HunterBranchRun branch;
    private final HunterPilot pilot;
    private final HunterRouteSession session;

    private HunterFrontPath.Found searched = HunterFrontPath.NOWHERE;

    private long areaRevision;
    private long foundRevision = -1;

    private long foundCell;

    private String decided = "";

    private String refusals = "";
    private Boolean frontGoalPresent;

    private String searchKey = "";

    private long searchedAt = -HunterPilotCourse.PASS_TICKS;

    private long searchNanos;

    private final HunterFrontChosen frontChosen = new HunterFrontChosen();

    private int searchRuns;

    void updateCandidates() {
        goalsRun.observePerception(new HunterFrontTerrain(navigation, player, session, pilot, position.grid()).waiting());
        selectCandidates();
        goalsRun.confirmEnd(exitsRun.registry());
        courseRun.course().judge();
    }

    private void selectCandidates() {
        navigation.fronts().refresh(position.grid(), HunterPilotCourse.cellOf(position.point()), HunterTrailFronts.radius(position.grid(), player.viewDistance()));
        produce();
        goalsRun.updateFollowCandidate();
        noteDecision();
    }

    private void produce() {
        long started = System.nanoTime();
        long here = HunterPilotCourse.cellOf(position.point());
        HunterFrontTerrain terrain = new HunterFrontTerrain(navigation, player, session, pilot, position.grid());
        boolean areaChanged = areaRevision != session.areaRevision();
        if (areaChanged) goalsRun.forgetAreaGoals();
        boolean searchRefreshDue = areaChanged || ((position.grid().perceptionRevision() != foundRevision || here != foundCell)
            && runState.clockTick() - searchedAt >= searchPause());
        if (searchRefreshDue) search(terrain, here);
        decide(terrain);
        if (goalsRun.frontGoal() == null && retryable() && runState.clockTick() - searchedAt >= searchPause()) {
            long refreshing = System.nanoTime();
            refresh(terrain, here);
            runState.noteTiming(HunterMeasurements::refresh, System.nanoTime() - refreshing);
        }
        if (exitsRun.watchReturn(here)) refresh(terrain, here);
        goalsRun.watchFront(here, exitsRun.returning() != null);
        goalsRun.rememberProduced();
        long refusing = System.nanoTime();
        refusals = goalsRun.frontGoal() == null ? goalsRun.refusals(terrain, goalsRun::unavailable) : "";
        runState.noteTiming(HunterMeasurements::refusals, System.nanoTime() - refusing);
        boolean present = goalsRun.frontGoal() != null;
        if (frontGoalPresent != null && frontGoalPresent != present) {
            runtime.log("GOAL_SOURCE_FLIP to=" + (present ? "AHEAD" : "BRANCH") + " refusals=[" + goalsRun.refusals(terrain, goalsRun::unavailable) + "] outcome="
                + goalsRun.frontPlan().outcome() + " pathLen=" + goalsRun.frontPlan().path().size() + " endMode=" + goalsRun.endMode());
        }
        frontGoalPresent = present;
        frontChosen.note(runtime::log, goalsRun.frontGoal(), goalsRun.frontPlan(), goalsRun.frontGoal() == null ? 0 : HunterFrontPath.cellsApart(goalsRun.frontGoal().target(), here));
        runState.noteTiming(HunterMeasurements::searches, searchRuns);
        searchRuns = 0;
        position.grid().measurements().fronts(System.nanoTime() - started);
    }

    private long searchPause() {
        long costTicks = (searchNanos + TICK_NANOS - 1) / TICK_NANOS;
        return Math.min(PAUSE_CAP_TICKS, Math.max(HunterPilotCourse.PASS_TICKS, costTicks * PAUSE_FACTOR));
    }

    private void decide(HunterFrontTerrain terrain) {
        long deciding = System.nanoTime();
        goalsRun.chooseFrom(searched, terrain);
        runState.noteTiming(HunterMeasurements::decide, System.nanoTime() - deciding);
    }

    private boolean retryable() {
        return exitsRun.areaReturnPending() || goalsRun.frontPlan().outcome() == HunterFrontPath.Outcome.DEAD_END || goalsRun.frontPlan().outcome() == HunterFrontPath.Outcome.RETURN || exitsRun.known().active()
            || exitsRun.orderWaiting()
            || exitsRun.closedSeen() && goalsRun.frontPlan().outcome() == HunterFrontPath.Outcome.LOST && !goalsRun.waitingForPerception();
    }

    private void refresh(HunterFrontTerrain terrain, long here) {
        search(terrain, here);
        decide(terrain);
    }

    private void search(HunterFrontTerrain terrain, long here) {
        long searching = System.nanoTime();
        searchedAt = runState.clockTick();
        searchRuns++;
        if (exitsRun.returning() == null && !exitsRun.peeking() && !goalsRun.endMode()) exitsRun.known().advance(position.grid().trailMap());
        HunterFrontPath.Found raw = HunterFrontPath.search(terrain, here, goalsRun.producedGoal(), branch.acquisitionHeading());
        noteSearch(raw, System.nanoTime() - searching, terrain.heldFronts());
        exitsRun.noteSeenExits(branch.acquisitionHeading());
        searched = exitsRun.settle(raw, here, terrain);
        searchNanos = System.nanoTime() - searching;
        runState.noteTiming(HunterMeasurements::search, searchNanos);
        areaRevision = session.areaRevision();
        foundRevision = position.grid().perceptionRevision();
        foundCell = here;
    }

    private void noteSearch(HunterFrontPath.Found raw, long nanos, int heldFronts) {
        if (!HunterDiagnostics.on()) return;
        String key = raw.outcome() + ":" + raw.census().view() + ":" + raw.census().far() + ":" + raw.census().edges();
        if (key.equals(searchKey)) return;
        searchKey = key;
        runtime.log("FRONT_SEARCH outcome=" + raw.outcome() + " near=" + raw.census().view() + " beyond=" + raw.census().far()
            + " edges=" + raw.census().edges() + " visited=" + raw.census().visited() + " heldFront=" + heldFronts + String.format(java.util.Locale.ROOT, " ms=%.1f", nanos / 1e6));
    }

    private void noteDecision() {
        if (!HunterDiagnostics.on()) return;
        String reason;
        if (goalsRun.frontGoal() == null) {
            reason = "none";
        } else {
            reason = goalsRun.frontGoal().reason() + (goalsRun.frontPlan().tie() ? "-tie" : "");
        }
        String key = reason + ":" + goalsRun.frontPlan().outcome() + ":" + HunterPilotCourse.describe(goalsRun.frontGoal() == null ? null : goalsRun.frontGoal().target());
        if (reason.equals("none")) reason += "[" + refusals + "]";
        if (key.equals(decided)) return;
        decided = key;
        runtime.log("GOAL_DECISION tick=" + runState.clockTick() + " player="
            + HunterPilotCourse.describe(HunterPilotCourse.cellOf(position.point())) + " outcome=" + goalsRun.frontPlan().outcome()
            + " front=" + HunterPilotCourse.describe(goalsRun.frontPlan().outcome() == HunterFrontPath.Outcome.FRONT ? goalsRun.frontPlan().path().getLast()
                : null) + " pathLen=" + goalsRun.frontPlan().path().size()
            + " flown=" + position.grid().flownCount(goalsRun.frontPlan().path())
            + " view=" + goalsRun.frontPlan().census().view() + " far=" + goalsRun.frontPlan().census().far() + " edges=" + goalsRun.frontPlan().census().edges()
            + " goal=" + HunterPilotCourse.describe(goalsRun.frontGoal() == null ? null : goalsRun.frontGoal().target()) + " reason=" + reason
            + (goalsRun.frontGoal() == null ? " cut=0 cutDx=unknown cutDz=unknown" : goalsRun.frontGoal().sectionLog()) + goalMeasure());
        runtime.log("FRONT_VIEW tick=" + runState.clockTick() + " fronts=" + frontView());
    }

    private String goalMeasure() {
        if (goalsRun.frontGoal() == null) return " goalDistanceChunks=unknown depthBefore=unknown depthAfter=unknown";
        double distance = Math.hypot(HunterCell.x(goalsRun.frontGoal().target()) + 0.5 - position.point().x(),
            HunterCell.z(goalsRun.frontGoal().target()) + 0.5 - position.point().z());
        Integer before = goalsRun.frontPlan().sections() == null ? null : goalsRun.frontPlan().sections().depth(goalsRun.frontGoal().cell());
        Integer after = goalsRun.frontPlan().sections() == null ? null : goalsRun.frontPlan().sections().depth(goalsRun.frontGoal().target());
        return String.format(Locale.ROOT, " goalDistanceChunks=%.3f depthBefore=%s depthAfter=%s", distance,
            before == null ? "unknown" : before, after == null ? "unknown" : after);
    }

    private String frontView() {
        StringBuilder fronts = new StringBuilder();
        for (HunterFrontPath.Other other : goalsRun.frontPlan().others()) {
            if (!other.origin().equals("fork")) continue;
            if (fronts.length() > 0) fronts.append(";");
            fronts.append(HunterPilotCourse.describe(other.cell())).append(":").append(other.depth());
        }
        return fronts.toString();
    }

    boolean admittedFront() { return areaRevision == session.areaRevision() && goalsRun.frontGoal() != null && goalsRun.frontGoal().admitted(); }

    HunterFollowGoal path(Sensors sensors) {
        if (selection.following()) return selection.goal();
        if (areaRevision != session.areaRevision() || goalsRun.frontGoal() == null || goalsRun.endMode()) return null;
        if (goalsRun.frontGoal().admitted() && !goalsRun.freeFollowing()) return null;
        List<HunterGroundPoint> path = new ArrayList<>(List.of(new HunterGroundPoint(sensors.x(), sensors.z())));
        if (goalsRun.frontGoal().centered() != null) {
            for (long cell : goalsRun.frontGoal().centered().path()) path.add(HunterPilotCourse.center(cell));
        } else {
            for (long cell : goalsRun.frontPlan().path().subList(0, goalsRun.frontGoal().index())) path.add(HunterPilotCourse.center(cell));
            path.add(HunterPilotCourse.center(goalsRun.frontGoal().cell()));
        }
        return new HunterFollowGoal(HunterGoalSource.AHEAD, List.copyOf(path));
    }




    HunterPilotCandidates(HunterPilotPosition position, HunterPilotCourse courseRun, HunterPilotGoals goalsRun, HunterPilotExits exitsRun,
                          HunterPilotOrders orders, HunterRunState runState, HunterNavigation navigation, HunterRouteRuntime runtime,
                          HunterSelectionRun selection, HunterPlayerView player, HunterBranchRun branch, HunterPilot pilot,
                          HunterRouteSession session) {
        this.position = position;
        this.courseRun = courseRun;
        this.goalsRun = goalsRun;
        this.exitsRun = exitsRun;
        this.orders = orders;
        this.runState = runState;
        this.navigation = navigation;
        this.runtime = runtime;
        this.selection = selection;
        this.player = player;
        this.branch = branch;
        this.pilot = pilot;
        this.session = session;
    }

}
