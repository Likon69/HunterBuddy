package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.hunter.journal.trace.HunterDiagnostics;
import com.hunterbuddy.behavior.hunter.trail.following.HunterTrailObservation;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingRun;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchControl;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterFlightRecovery;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.search.HunterSearchSlots;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchChoice;
import com.hunterbuddy.behavior.hunter.route.acquisition.HunterAcquisition;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchRun;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterCourse;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.search.HunterGroupCandidates;
import com.hunterbuddy.behavior.hunter.search.HunterGroupLookup;
import com.hunterbuddy.behavior.hunter.search.HunterGroupRules;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.util.Objects;
import net.minecraft.util.math.BlockPos;

final class HunterPilotProgress {
    private final HunterPilotPosition position;
    private final HunterPilotCourse courseRun;
    private final HunterPilotGoals goalsRun;
    private final HunterRunState runState;
    private final HunterSettings settings;
    private final HunterRouteSession session;
    private final HunterRouteRuntime runtime;
    private final HunterBranchRun branch;
    private final HunterAcquisition acquisition;
    private final HunterBranchChoice choice;
    private final HunterSearchSlots search;
    private final HunterNavigation navigation;
    private final HunterFlightRecovery flightRecovery;
    private final HunterPlayerView player;
    private final HunterBranchControl branchControl;
    private final HunterCrossingRun crossingRun;
    private final HunterTrailObservation trailObservation;

    private long evaluatedAt = Long.MIN_VALUE;
    private long stableSince = -1;
    private long stableRevision = -1;
    private Long stableEnd;
    private HunterGroundPoint stablePlayer;
    private long waitSince = -1;
    private long waitSeenAt = -1;
    private long waitRevision = -1;
    private Long waitEnd;
    private HunterGroundPoint waitPlayer;


    boolean beginEvaluation() {
        long tick = runState.clockTick();
        if (evaluatedAt == tick) return false;
        if (evaluatedAt < tick - 1) restartStall();
        evaluatedAt = tick;
        return true;
    }

    void noteMovement(Sensors sensors) {
        HunterGroundPoint here = new HunterGroundPoint(sensors.x() / HunterPilotCourse.CELL_BLOCKS, sensors.z() / HunterPilotCourse.CELL_BLOCKS);
        if (stablePlayer == null || here.distanceTo(stablePlayer) * HunterPilotCourse.CELL_BLOCKS <= settings.integer("stalled-move-blocks")) return;
        stableSince = runState.clockTick();
        stablePlayer = here;
    }

    void trackStall() {
        HunterGroundPoint player = position.point();
        HunterGrid grid = position.grid();
        HunterCourse course = courseRun.course();
        boolean arrived = position.grounded() && goalsRun.hasReachedGoals() && player.distanceTo(HunterPolyline.point(course.end())) <= grid.trailMap().width() / 2 + 1;
        boolean unmoved = stablePlayer != null && player.distanceTo(stablePlayer) * HunterPilotCourse.CELL_BLOCKS <= settings.integer("stalled-move-blocks");
        boolean unchanged = unmoved && Objects.equals(stableEnd, course.end()) && stableRevision == grid.perceptionRevision();
        if (!arrived || !unchanged || stableSince < 0) {
            stableSince = runState.clockTick();
            stablePlayer = player;
        }
        stableEnd = course.end();
        stableRevision = grid.perceptionRevision();
    }

    void trackWait() {
        HunterGroundPoint player = position.point();
        boolean continuing = goalsRun.waitingForPerception() && waitPlayer != null && runState.clockTick() - waitSeenAt <= 1
            && player.distanceTo(waitPlayer) * HunterPilotCourse.CELL_BLOCKS <= this.settings.integer("stalled-move-blocks")
            && Objects.equals(waitEnd, courseRun.course().end()) && waitRevision == position.grid().perceptionRevision();
        long tick = runState.clockTick();
        HunterSettings settings = this.settings;
        waitSeenAt = tick;
        if (!continuing) {
            waitSince = tick;
            waitPlayer = player;
            waitEnd = courseRun.course().end();
            waitRevision = position.grid().perceptionRevision();
            return;
        }
        if (tick - waitSince < settings.integer("stalled-wait-ticks")) return;
        waitSince = tick;
        if (knownGroupAvailable()) {
            branchControl.suspendForMissingData(waitRevision, crossingRun.skipSelected());
            return;
        }
        runtime.log("PERCEPTION_WAIT tick=" + tick + " player=" + HunterPilotCourse.describe(HunterPilotCourse.cellOf(player)) + " revision=" + waitRevision
            + " reason=data-unavailable alternative=none action=wait backoff=" + settings.integer("stalled-wait-ticks"));
    }

    private boolean knownGroupAvailable() {
        HunterGrid grid = runtime.regions().grid();
        return grid != null && HunterGroupLookup.find(session, choice, search, navigation, HunterGroupCandidates.fromGrid(grid), HunterGroupRules.of(settings),
            branch.branchIdentity(grid)).stream()
            .anyMatch(group -> flightRecovery.flightTargetAllowed(group.point(player.feet().getY()))
                && navigation.dataSearchLineOnTrail(group.chunkX(), group.chunkZ()));
    }

    void restartStall() { stableSince = runState.clockTick(); }

    int stalledTicks() {
        if (evaluatedAt < runState.clockTick() - 1) return 0;
        return stableSince < 0 ? 0 : (int) (runState.clockTick() - stableSince);
    }
    private final HunterPilotDiagnostics diagnostics;

    void diagnose() {
        if (!HunterDiagnostics.on()) return;
        String candidates = " follow=" + HunterPilotCourse.describe(goalsRun.followCandidate()) + " observe=none near=none";
        String state = "branch=" + courseRun.branchId() + " following=" + branch.following() + " pending=" + goalsRun.waitingForPerception()
            + " end=" + trailObservation.nativeEndConfirmed() + " endMode=" + goalsRun.endMode() + candidates;
        diagnostics.note("PILOT_DECISION", state, state + " index=" + courseRun.course().index() + " cursor=" + courseRun.cursor()
            + " tip=" + (courseRun.course().empty() ? "none" : HunterPilotCourse.describe(courseRun.course().end())) + " size=" + courseRun.course().line().size()
            + " width=" + (position.grid() == null ? "none" : position.grid().trailMap().width()) + " margin=" + position.landingMargin()
            + " search=" + courseRun.searchRefusals() + " candidateChecks={}");
    }

    void noteGoal(BlockPos actual) {
        if (!HunterDiagnostics.on()) return;
        String goal = actual == null ? "none" : actual.toShortString();
        diagnostics.note("FOLLOW_GOAL", courseRun.branchId() + ":" + goal + ":" + goalsRun.endMode(), "branch=" + courseRun.branchId() + " destination=" + goal
            + " endMode=" + goalsRun.endMode() + " selected=" + HunterPilotCourse.describe(goalsRun.followCandidate()));
    }

    void noteBehindFronts(int count, boolean closed) {
        diagnostics.note("FRONT_BEHIND", count + ":" + closed, "reason=" + (closed ? "no-forward-front" : "rear-fronts-deferred") + " count=" + count);
    }

    HunterPilotProgress(HunterPilotPosition position, HunterPilotCourse courseRun, HunterPilotGoals goalsRun, HunterRunState runState,
                        HunterSettings settings, HunterRouteSession session, HunterRouteRuntime runtime, HunterBranchRun branch,
                        HunterAcquisition acquisition, HunterBranchChoice choice, HunterSearchSlots search, HunterNavigation navigation,
                        HunterFlightRecovery flightRecovery, HunterPlayerView player, HunterBranchControl branchControl,
                        HunterCrossingRun crossingRun, HunterTrailObservation trailObservation) {
        this.position = position;
        this.courseRun = courseRun;
        this.goalsRun = goalsRun;
        this.runState = runState;
        this.settings = settings;
        this.session = session;
        this.runtime = runtime;
        this.branch = branch;
        this.acquisition = acquisition;
        this.choice = choice;
        this.search = search;
        this.navigation = navigation;
        this.flightRecovery = flightRecovery;
        this.player = player;
        this.branchControl = branchControl;
        this.crossingRun = crossingRun;
        this.trailObservation = trailObservation;
        diagnostics = new HunterPilotDiagnostics(runState, runtime);
    }

}
