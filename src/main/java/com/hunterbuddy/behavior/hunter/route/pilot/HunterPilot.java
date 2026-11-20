package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.following.HunterFollowGoal;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterCourse;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineTrack;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.route.orders.HunterPilotCrossingOrders;
import com.hunterbuddy.behavior.hunter.route.orders.HunterPilotOrders;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExit;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.List;
import net.minecraft.util.math.BlockPos;

public final class HunterPilot {

    private final HunterRoute route;
    private final HunterPilotPosition position;
    private final HunterPilotCourse courseRun;
    private final HunterPilotGoals goalsRun;

    private final HunterPilotProgress progress;
    private final HunterPilotCrossingOrders crossingOrders;
    private final HunterPilotOrders orders;
    private final HunterPilotExits exitsRun;
    private final HunterPilotCandidates candidates;

    public HunterPilot(HunterRoute route) {
        this.route = route;
        position = new HunterPilotPosition(route);
        courseRun = new HunterPilotCourse(route, position);
        goalsRun = new HunterPilotGoals(route, position, courseRun);
        progress = new HunterPilotProgress(route, position, courseRun, goalsRun);
        exitsRun = new HunterPilotExits(route, position, goalsRun);
        orders = exitsRun.orders();
        crossingOrders = orders.crossings();
        candidates = new HunterPilotCandidates(route, position, courseRun, goalsRun, exitsRun, orders);
    }

    public boolean endConfirmed() { return goalsRun.endConfirmed(); }
    public HunterActivity.Target activityTarget() { return goalsRun.activityTarget(); }
    public boolean activityReturning() { return exitsRun.activityReturning(); }
    public String activityReason() { return goalsRun.activityReason(exitsRun.returning()); }

    public List<Long> returnPath() { return exitsRun.returnPath(); }
    public boolean endMode() { return goalsRun.endMode(); }

    public void evaluate(Sensors sensors) {
        if (!progress.beginEvaluation()) return;
        orders.applyMapOrders();
        courseRun.beginEvaluation();
        goalsRun.rememberRejection();
        goalsRun.beginEvaluation();
        if (route.selection().active()) courseRun.prepareFlightFacts(sensors);
        else if (courseRun.prepareBranch(goalsRun, exitsRun)) courseRun.evaluateCourse(sensors, candidates, progress, goalsRun);
        progress.diagnose();
    }

    public double clickHeading() { return orders.clickHeading(); }

    public String crossSelectionOrder(HunterMapOrders.Order cellOrder, List<HunterLineTrack> tracks, String text) {
        return crossingOrders.crossSelectionOrder(cellOrder, tracks, text); }

    public boolean selectionCrossing() { return crossingOrders.selectionCrossing(); }

    public long crossCell() { return crossingOrders.crossCell(); }

    public boolean crossingOrdered(HunterNode node) { return crossingOrders.crossingOrdered(node); }

    public void cancelMapOrder() { orders.cancelMapOrder(); }

    public void enterSelectedBranch(String id) { courseRun.enterSelectedBranch(id, goalsRun, exitsRun); }

    public int exitsCreated() { return exitsRun.exitsCreated(); }
    public int exitsForgotten() { return exitsRun.exitsForgotten(); }
    public int exitsOpen() { return exitsRun.exitsOpen(); }

    public void observeSelectionExits() { exitsRun.observeSelectionExits(); }

    public void noteMovement(Sensors sensors) { progress.noteMovement(sensors); }

    public List<HunterExit> exitState() { return exitsRun.exitState(); }

    public void beginLineTrails() { exitsRun.beginLineTrails(); }

    public int lineTrailsSeen() { return exitsRun.lineTrailsSeen(); }

    public void observeLineTrails() { exitsRun.observeLineTrails(); }

    public boolean noOpenExits(HunterDimension dimension) { return exitsRun.noOpenExits(dimension); }

    public void restoreExits(List<HunterExit> saved) { exitsRun.restoreExits(saved); }

    public void restartStall() { progress.restartStall(); }

    public int stalledTicks() { return progress.stalledTicks(); }

    public void noteGoal(BlockPos actual) { progress.noteGoal(actual); }

    public double forwardHeading() { return exitsRun.forwardHeading(); }

    public void noteBehindFronts(int count, boolean closed) { progress.noteBehindFronts(count, closed); }

    public HunterFollowGoal path(Sensors sensors) {
        evaluate(sensors);
        return candidates.path(sensors);
    }

    public BlockPos destination(BlockPos proposed, Sensors sensors) { return goalsRun.destination(proposed, sensors); }

    public void noteFlightFailure() { goalsRun.noteFlightFailure(); }

    public HunterCourse course() { return courseRun.course(); }

    public String courseEndOffset() {
        HunterCourse course = route.pilot().course();
        return course.empty() ? "none" : (HunterCell.x(course.end()) - route.navigation().x()) + "," + (HunterCell.z(course.end()) - route.navigation().z());
    }

}
