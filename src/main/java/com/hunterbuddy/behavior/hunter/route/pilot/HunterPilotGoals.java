package com.hunterbuddy.behavior.hunter.route.pilot;

import java.util.function.BooleanSupplier;
import com.hunterbuddy.behavior.hunter.route.acquisition.HunterAcquisition;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingRun;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailFronts;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBranchRequests;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.trail.following.HunterTrailObservation;
import com.hunterbuddy.behavior.mc.navigation.BaritoneBridge;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterMovement;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.resource.Outputs;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterFlightRecovery;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchRun;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionRun;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirApproach;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.nodes.flight.BaritoneElytraTo;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExitRegistry;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontGoal;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontTerrain;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.util.math.BlockPos;

public final class HunterPilotGoals {
    private final HunterPilotPosition position;
    private final HunterPilotCourse courseRun;
    private final Outputs outputs;
    private final HunterRunState runState;
    private final HunterRouteRuntime runtime;
    private final HunterSelectionRun selection;
    private final BooleanSupplier directOrder;
    private final BooleanSupplier freeFollow;
    private final HunterFlightRecovery flightRecovery;
    private final HunterMovement movement;
    private final BaritoneBridge baritone;
    private final HunterTrailObservation trailObservation;
    private final HunterRouteSession session;
    private final HunterBranchRequests requests;
    private final HunterPlayerView player;
    private final HunterNavigation navigation;
    private final HunterCrossingRun crossingRun;
    private final HunterBranchRun branch;
    private final HunterAcquisition acquisition;

    private final Map<String, Set<Long>> refused = new HashMap<>();

    private final Map<String, Set<Long>> reached = new HashMap<>();

    private final Map<String, Map<Long, Integer>> failures = new HashMap<>();

    private BlockPos destination;

    private boolean flewToDestination;

    private boolean failedGoal;

    private boolean relaunchPending;

    private boolean failedEnded;

    private final HunterFrontGoal goals = new HunterFrontGoal();
    private final HunterFrontStall stall;
    private double heldDistance;
    private long heldSince;

    static final int FLIGHT_FAILURES_PER_GOAL = 3;

    private boolean withinZone(Sensors sensors) {
        return destination != null && Math.hypot(sensors.x() - destination.getX(), sensors.z() - destination.getZ()) <= position.landingMargin();
    }

    private void missEpisode(Sensors sensors) {
        long cell = HunterPilotCourse.cellOf(destination);
        int attempts = countFailure(cell);
        double distance = Math.hypot(sensors.x() - destination.getX(), sensors.z() - destination.getZ());
        runtime.log("FLIGHT_MISSED tick=" + runState.clockTick() + " goal=" + destination.toShortString()
            + " reason=landed-out-of-zone distance=" + Math.round(distance) + " limit=" + Math.round(position.landingMargin()) + " attempts=" + attempts);
        if (attempts >= FLIGHT_FAILURES_PER_GOAL) abandonGoal(cell);
        relaunchPending = true;
        flewToDestination = failedGoal = false;
        destination = null;
    }

    private void abandonGoal(long cell) {
        refused.computeIfAbsent(courseRun.memoryKey(), key -> new HashSet<>()).add(cell);
        runtime.log("TRANSIT_ABANDONED tick=" + runState.clockTick() + " goal=" + HunterCell.x(cell) + "," + HunterCell.z(cell) + " reason=budget-exhausted");
    }

    private int countFailure(long cell) {
        return failures.computeIfAbsent(courseRun.memoryKey(), key -> new HashMap<>()).merge(cell, 1, Integer::sum);
    }

    BlockPos destination(BlockPos proposed, Sensors sensors) {
        if (outsideArea(destination)) {
            destination = null;
            flewToDestination = failedGoal = failedEnded = relaunchPending = false;
        }
        if (outsideArea(proposed)) proposed = null;
        rememberRejection();
        if (destination != null && blockedDestinationHeld(sensors)) return destination;
        noteFlight(sensors);
        renewAfterFailure();
        if (relaunchPending && destination != null && !outputs.completedElytra(destination)) relaunchPending = false;
        boolean finished = !relaunchPending && (destinationCompleted(sensors) || landedAfterFlight(sensors));
        boolean completed = finished && withinZone(sensors);
        if (finished && !completed) {
            missEpisode(sensors);
            return null;
        }
        if (completed) reached.computeIfAbsent(courseRun.memoryKey(), key -> new HashSet<>()).add(HunterPilotCourse.cellOf(destination));
        if (proposed != null && unavailable(HunterPilotCourse.cellOf(proposed))) proposed = null;
        if (!completed && groundCommandHeld(sensors)) return destination;
        if (proposed != null) return adopt(proposed, sensors);
        if (destination != null && !unavailable(HunterPilotCourse.cellOf(destination)) && !completed
            && (baritone.elytraActive() || outputs.launchedElytra(destination))) {
            return destination;
        }
        return destination = null;
    }

    private boolean outsideArea(BlockPos point) {
        return point != null && session.outsideArea(session.dimension(), HunterPilotCourse.cellOf(point));
    }

    private void renewAfterFailure() {
        if (!failedGoal || destination == null) {
            failedEnded = false;
            return;
        }
        if (outputs.completedElytra(destination)) failedEnded = true;
        else if (failedEnded) failedGoal = flewToDestination = failedEnded = false;
    }

    private boolean keptStillUsable(Sensors sensors) {
        return !(flewToDestination && sensors.onGround() && !sensors.gliding());
    }

    private BlockPos adopt(BlockPos proposed, Sensors sensors) {
        if (destination != null && proposed.getX() == destination.getX() && proposed.getZ() == destination.getZ()
            && proposed.getY() < destination.getY() + HunterAirApproach.RETARGET_HEIGHT && keptStillUsable(sensors)) return destination;
        if (destination != null && (proposed.getX() != destination.getX() || proposed.getZ() != destination.getZ()) && holding(sensors)) return destination;
        if (!proposed.equals(destination)) flewToDestination = failedGoal = failedEnded = false;
        destination = proposed.toImmutable();
        heldDistance = position.blocksTo(destination);
        heldSince = runState.clockTick();
        return destination;
    }

    private boolean holding(Sensors sensors) {
        if (failedGoal || !keptStillUsable(sensors) || unavailable(HunterPilotCourse.cellOf(destination))) return false;
        double distance = position.blocksTo(destination);
        if (session.area() != null && (distance <= BaritoneElytraTo.ARRIVAL_RANGE || outputs.completedElytra(destination))) return false;
        long ticks = runState.clockTick() - heldSince;
        if (distance <= heldDistance - BaritoneElytraTo.ARRIVAL_RANGE) return false;
        if (ticks < HunterStallClock.STALL_TICKS) return true;
        runtime.log("GOAL_HELD goal=" + destination.getX() + "," + destination.getY() + "," + destination.getZ()
            + " ticks=" + ticks + " end=kept distance=" + Math.round(distance));
        heldSince = runState.clockTick();
        return true;
    }

    private void noteFlight(Sensors sensors) {
        if (destination == null) return;
        if (sensors.gliding()) flewToDestination = true;
        if (flewToDestination && sensors.gliding() && !baritone.elytraActive() && outputs.launchedElytra(destination)) failedGoal = true;
    }

    private boolean landedAfterFlight(Sensors sensors) {
        return destination != null && flewToDestination && !failedGoal && sensors.onGround() && !sensors.gliding()
            && !baritone.elytraActive() && outputs.completedElytra(destination);
    }

    private boolean destinationCompleted(Sensors sensors) {
        return destination != null && !failedGoal && sensors.onGround() && !sensors.gliding() && outputs.completedElytra(destination)
            && Math.hypot(sensors.x() - destination.getX(), sensors.z() - destination.getZ()) <= position.landingMargin();
    }

    private boolean groundCommandHeld(Sensors sensors) {
        return destination != null && !flewToDestination && sensors.onGround() && !sensors.gliding() && !unavailable(HunterPilotCourse.cellOf(destination))
            && outputs.launchedElytra(destination);
    }

    void noteFlightFailure() {
        if (destination == null || courseRun.memoryKey() == null) return;
        failedGoal = true;
        long cell = HunterPilotCourse.cellOf(destination);
        int count = countFailure(cell);
        runtime.log("PILOT_FLIGHT_FAILURE goal=" + destination.toShortString() + " attempts=" + count);
        if (count >= FLIGHT_FAILURES_PER_GOAL) refused.computeIfAbsent(courseRun.memoryKey(), key -> new HashSet<>()).add(cell);
    }

    void rememberRejection() {
        if (destination != null && courseRun.memoryKey() != null && flightRecovery.rejectedFlight(destination) != null)
            refused.computeIfAbsent(courseRun.memoryKey(), key -> new HashSet<>()).add(HunterPilotCourse.cellOf(destination));
    }

    boolean unavailable(long cell) {
        return refused.getOrDefault(courseRun.memoryKey(), Set.of()).contains(cell) || isReached(cell) || stall.skipped(cell)
            || flightRecovery.rejectedFlight(navigation.point(cell, player.feet().getY())) != null;
    }

    boolean isReached(long cell) { return reached.getOrDefault(courseRun.memoryKey(), Set.of()).contains(cell); }

    boolean hasReachedGoals() { return !reached.getOrDefault(courseRun.memoryKey(), Set.of()).isEmpty(); }



    BlockPos destination() {
        return destination;
    }

    boolean keptDestinationReached() {
        return destination != null && position.blocksTo(destination) <= BaritoneElytraTo.ARRIVAL_RANGE;
    }

    void releaseDestination() { destination = null; }

    void beginBranch() {
        destination = null;
        followCandidate = null;
        trailObservation.noteNativeEnd(false);
    }

    void noteReached(long cell) {
        reached.computeIfAbsent(courseRun.memoryKey(), key -> new HashSet<>()).add(cell);
    }

    HunterFrontGoal.Goal choose(HunterFrontTerrain terrain, java.util.function.LongPredicate unavailable) {
        long here = HunterPilotCourse.cellOf(position.point());
        return goals.choose(found, terrain, unavailable, cell -> freeFollow.getAsBoolean() && terrain.ahead(here, cell));
    }

    boolean freeFollowing() { return freeFollow.getAsBoolean(); }

    boolean reachable(HunterFrontPath.Found found, HunterFrontTerrain terrain, java.util.function.LongPredicate unavailable) {
        return goals.reachable(found, terrain, unavailable);
    }

    String refusals(HunterFrontTerrain terrain, java.util.function.LongPredicate unavailable) {
        return goals.refusals(found, terrain, unavailable);
    }

    void forgetAreaGoals() {
        beginEvaluation();
        resetChoice();
        produced = null;
        followCandidate = null;
        stall.forget();
        trailObservation.noteNativeEnd(false);
    }

    void resetChoice() {
        goals.reset();
    }

    private Long followCandidate;

    private boolean perceptionPending = true;

    private long relocationAt = Long.MIN_VALUE;

    private boolean relocation;

    private HunterFrontPath.Found found = HunterFrontPath.NOWHERE;

    private HunterFrontGoal.Goal goal;

    private HunterFrontGoal.Goal produced;

    HunterActivity.Target activityTarget() {
        return destination != null ? HunterActivity.Target.block(destination, "trail")
            : goal == null ? null : HunterActivity.Target.cell(goal.target(), "trail");
    }

    String activityReason(String returning, String reason) {
        HunterSelectionRun selection = this.selection;
        if (selection.active()) {
            var plan = selection.plan();
            return "Following selection " + Math.min(plan.index() + 1, plan.steps().size()) + "/" + plan.steps().size();
        }
        if (directOrder.getAsBoolean()) return "Flying to the ordered point";
        if (returning != null) return reason != null ? reason : "The current trail has no open front";
        if (goal == null) return "Waiting for a usable trail goal";
        return switch (found.outcome()) {
            case FRONT -> "Unvisited trail ahead";
            case REACH -> "Continuing to the known trail edge";
            case RETURN -> "Returning to an open exit";
            case DEAD_END -> "Checking the trail end";
            case CLOSED -> "The known trail is finished";
            default -> "Waiting for trail data";
        };
    }

    boolean endMode() {
        if (selection.active()) return !selection.following();
        if (directOrder.getAsBoolean()) return true;
        HunterBranchRun branch = this.branch;
        return !branch.following() || trailObservation.nativeEndConfirmed() || acquisition.returningToAnchor() || branch.frontierChosen()
            || branch.returnToTrailDue()
            || relocationDue();
    }

    private boolean relocationDue() {
        if (relocationAt != runState.clockTick()) {
            relocationAt = runState.clockTick();
            relocation = (session.area() == null && crossingRun.crossingDueNow()) || trailObservation.inspectionPending() || requests.requestDue();
        }
        return relocation;
    }

    void confirmEnd(HunterExitRegistry exits) {
        boolean confirmed = !perceptionPending && found.outcome() == HunterFrontPath.Outcome.CLOSED && found.others().isEmpty();
        int open = exits.open(session.dimension()).size();
        if (confirmed && !trailObservation.nativeEndConfirmed()) runtime.log("TRAIL_END tick=" + runState.clockTick() + " player="
            + HunterPilotCourse.describe(HunterPilotCourse.cellOf(position.point())) + " reason=" + (open == 0 ? "closed" : session.area() != null ? "area-transit" : "all-refused") + " open=" + open);
        trailObservation.noteNativeEnd(confirmed);
    }

    void awaitPerception() {
        perceptionPending = true;
        trailObservation.noteNativeEnd(false);
        followCandidate = null;
    }

    void beginEvaluation() {
        goal = null;
        found = HunterFrontPath.NOWHERE;
    }

    void markCourseMissing() {
        perceptionPending = true;
        trailObservation.noteNativeEnd(false);
    }

    void observePerception(boolean waiting) {
        perceptionPending = waiting;
    }

    void updateFollowCandidate() {
        followCandidate = goal == null ? null : goal.target();
    }

    void chooseFrom(HunterFrontPath.Found searched, HunterFrontTerrain terrain) {
        found = searched;
        goal = choose(terrain, this::unavailable);
    }

    boolean frontSkipped(long cell) { return stall.skipped(cell); }

    void watchFront(long here, boolean returning) {
        stall.leave(here, HunterTrailFronts.radius(position.grid(), player.viewDistance()));
        if (goal == null || returning || found.outcome() != HunterFrontPath.Outcome.FRONT) stall.idle();
        else stall.watch(courseRun.memoryKey() == null ? "" : courseRun.memoryKey(), goal.target(), here, HunterTrailHeadings.midView(player.viewDistance()),
            runState.clockTick());
    }

    void rememberProduced() {
        if (goal != null) produced = goal;
    }

    HunterFrontGoal.Goal frontGoal() {
        return goal;
    }

    public HunterFrontPath.Found frontPlan() {
        return found;
    }

    HunterFrontGoal.Goal producedGoal() {
        return produced;
    }

    Long followCandidate() {
        return followCandidate;
    }

    boolean waitingForPerception() {
        return perceptionPending;
    }

    private boolean blockedDestinationHeld(Sensors sensors) {
        HunterFlightRecovery recovery = flightRecovery;
        return recovery.blockedFlightControlRequired(sensors, movement.flightTarget())
            && recovery.rejectedFlight(destination) == null && recovery.flightTargetAllowed(destination);
    }

    HunterPilotGoals(HunterPilotPosition position, HunterPilotCourse courseRun, Outputs outputs, HunterRunState runState,
                     HunterRouteRuntime runtime, HunterSelectionRun selection, HunterFlightRecovery flightRecovery,
                     HunterMovement movement, BaritoneBridge baritone, HunterTrailObservation trailObservation, HunterRouteSession session,
                     HunterBranchRequests requests, HunterPlayerView player, HunterNavigation navigation, HunterCrossingRun crossingRun,
                     HunterBranchRun branch, HunterAcquisition acquisition, BooleanSupplier directOrder, BooleanSupplier freeFollow) {
        this.directOrder = directOrder;
        this.stall = new HunterFrontStall(runtime);
        this.freeFollow = freeFollow;
        this.position = position;
        this.courseRun = courseRun;
        this.outputs = outputs;
        this.runState = runState;
        this.runtime = runtime;
        this.selection = selection;
        this.flightRecovery = flightRecovery;
        this.movement = movement;
        this.baritone = baritone;
        this.trailObservation = trailObservation;
        this.session = session;
        this.requests = requests;
        this.player = player;
        this.navigation = navigation;
        this.crossingRun = crossingRun;
        this.branch = branch;
        this.acquisition = acquisition;
    }

}
