package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterCourse;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.search.HunterGroupCandidates;
import com.hunterbuddy.behavior.hunter.search.HunterGroupLookup;
import com.hunterbuddy.behavior.hunter.search.HunterGroupRules;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.util.Objects;
import net.minecraft.util.math.BlockPos;

final class HunterPilotProgress {
    private final HunterRoute route;
    private final HunterPilotPosition position;
    private final HunterPilotCourse courseRun;
    private final HunterPilotGoals goalsRun;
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

    HunterPilotProgress(HunterRoute route, HunterPilotPosition position, HunterPilotCourse courseRun, HunterPilotGoals goalsRun) {
        this.route = route;
        this.position = position;
        this.courseRun = courseRun;
        this.goalsRun = goalsRun;
        diagnostics = new HunterPilotDiagnostics(route);
    }

    boolean beginEvaluation() {
        long tick = route.runState().clockTick();
        if (evaluatedAt == tick) return false;
        if (evaluatedAt < tick - 1) restartStall();
        evaluatedAt = tick;
        return true;
    }

    void noteMovement(Sensors sensors) {
        HunterGroundPoint here = new HunterGroundPoint(sensors.x() / HunterPilotCourse.CELL_BLOCKS, sensors.z() / HunterPilotCourse.CELL_BLOCKS);
        if (stablePlayer == null || here.distanceTo(stablePlayer) * HunterPilotCourse.CELL_BLOCKS <= route.settings().integer("stalled-move-blocks")) return;
        stableSince = route.runState().clockTick();
        stablePlayer = here;
    }

    void trackStall() {
        HunterGroundPoint player = position.point();
        HunterGrid grid = position.grid();
        HunterCourse course = courseRun.course();
        boolean arrived = position.grounded() && goalsRun.hasReachedGoals() && player.distanceTo(HunterPolyline.point(course.end())) <= grid.trailMap().width() / 2 + 1;
        boolean unmoved = stablePlayer != null && player.distanceTo(stablePlayer) * HunterPilotCourse.CELL_BLOCKS <= route.settings().integer("stalled-move-blocks");
        boolean unchanged = unmoved && Objects.equals(stableEnd, course.end()) && stableRevision == grid.perceptionRevision();
        if (!arrived || !unchanged || stableSince < 0) {
            stableSince = route.runState().clockTick();
            stablePlayer = player;
        }
        stableEnd = course.end();
        stableRevision = grid.perceptionRevision();
    }

    void trackWait() {
        HunterGroundPoint player = position.point();
        boolean continuing = goalsRun.waitingForPerception() && waitPlayer != null && route.runState().clockTick() - waitSeenAt <= 1
            && player.distanceTo(waitPlayer) * HunterPilotCourse.CELL_BLOCKS <= route.settings().integer("stalled-move-blocks")
            && Objects.equals(waitEnd, courseRun.course().end()) && waitRevision == position.grid().perceptionRevision();
        long tick = route.runState().clockTick();
        HunterSettings settings = route.settings();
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
            route.branchControl().suspendForMissingData(waitRevision, route.crossingRun().skipSelected());
            return;
        }
        route.runtime().log("PERCEPTION_WAIT tick=" + tick + " player=" + HunterPilotCourse.describe(HunterPilotCourse.cellOf(player)) + " revision=" + waitRevision
            + " reason=data-unavailable alternative=none action=wait backoff=" + settings.integer("stalled-wait-ticks"));
    }

    private boolean knownGroupAvailable() {
        HunterGrid grid = route.runtime().regions().grid();
        return grid != null && HunterGroupLookup.find(route, HunterGroupCandidates.fromGrid(grid), HunterGroupRules.of(route.settings()),
            route.branch().branchIdentity(grid)).stream()
            .anyMatch(group -> route.flightRecovery().flightTargetAllowed(group.point(route.player().feet().getY()))
                && route.navigation().dataSearchLineOnTrail(group.chunkX(), group.chunkZ()));
    }

    void restartStall() { stableSince = route.runState().clockTick(); }

    int stalledTicks() {
        if (evaluatedAt < route.runState().clockTick() - 1) return 0;
        return stableSince < 0 ? 0 : (int) (route.runState().clockTick() - stableSince);
    }
    private final HunterPilotDiagnostics diagnostics;

    void diagnose() {
        String candidates = " follow=" + HunterPilotCourse.describe(goalsRun.followCandidate()) + " observe=none near=none";
        String state = "branch=" + courseRun.branchId() + " following=" + route.branch().following() + " pending=" + goalsRun.waitingForPerception()
            + " end=" + route.trailObservation().nativeEndConfirmed() + " endMode=" + goalsRun.endMode() + candidates;
        diagnostics.note("PILOT_DECISION", state, state + " index=" + courseRun.course().index() + " cursor=" + courseRun.cursor()
            + " tip=" + (courseRun.course().empty() ? "none" : HunterPilotCourse.describe(courseRun.course().end())) + " size=" + courseRun.course().line().size()
            + " width=" + (position.grid() == null ? "none" : position.grid().trailMap().width()) + " margin=" + position.landingMargin()
            + " search=" + courseRun.searchRefusals() + " candidateChecks={}");
    }

    void noteGoal(BlockPos actual) {
        String goal = actual == null ? "none" : actual.toShortString();
        diagnostics.note("FOLLOW_GOAL", courseRun.branchId() + ":" + goal + ":" + goalsRun.endMode(), "branch=" + courseRun.branchId() + " destination=" + goal
            + " endMode=" + goalsRun.endMode() + " selected=" + HunterPilotCourse.describe(goalsRun.followCandidate()));
    }

    void noteBehindFronts(int count, boolean closed) {
        diagnostics.note("FRONT_BEHIND", count + ":" + closed, "reason=" + (closed ? "no-forward-front" : "rear-fronts-deferred") + " count=" + count);
    }
}
