package com.hunterbuddy.behavior.hunter.flight.following;

import com.hunterbuddy.behavior.hunter.flight.travel.HunterTravelTree;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirApproach;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterAwaitTrailGoal;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterNativeCourse;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterNativeTargetWait;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionPlan;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterCellKnowledge;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.nodes.flight.BaritoneElytraFollow;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.flow.ReactiveSelector;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

public final class HunterTrailCourse extends HunterNativeCourse {
    static final double BARITONE_LANDING_BLOCKS = 48;
    private static final double TARGET_MARGIN_BLOCKS = 16;
    private static final double MIN_TARGET_CHANGE_BLOCKS = 8;
    private static final double TRAIL_SAMPLE_BLOCKS = 16;
    private static final int HEADING_TURN_TICKS = 20;
    private BlockPos staleCommand;
    private final HunterRoute route;

    HunterTrailCourse(HunterRoute route, FlightPlan plan, Supplier<BlockPos> destination) {
        super(plan, route.settings(), destination, route.runtime()::log, route.flightDistance(),
            () -> route.crossingRun().flightHeld(route.session().dimension()), route.crossingRun().ascentShaft()::contains, route.lava()::onEscapePlatform,
            HunterTravelTree.portalTakeoff(route, plan));
        this.route = route;
    }

    @Override
    public Node flight() {
        Condition commandCurrent = new Condition("trail goal commanded", sensors -> commandCurrent());
        return new ReactiveSelector("trail-flight",
            new Guard(commandCurrent, new BaritoneElytraFollow(HunterNativeCourse.destinationKey(), plan().baritone(), plan().outputs(), this::noteAirborne,
                route.branch()::frontierChosen)),
            new Guard(commandCurrent.not(), new HunterAwaitTrailGoal(this)));
    }

    public void markCommandStale() { staleCommand = commandState().commanded(); }

    @Override
    public String selectionTrace() {
        HunterSelectionPlan selected = route.selection().plan();
        return selected == null ? "none" : (selected.index() + 1) + "/" + selected.steps().size() + ":" + selected.vertex();
    }

    private boolean commandCurrent() {
        BlockPos goal = destination().get();
        return goal != null && (goal.equals(commandState().commanded()) || !Objects.equals(commandState().commanded(), staleCommand));
    }

    @Override
    public BlockPos nextTarget(HunterNativeTargetWait wait) { return destination().get(); }

    @Override
    public boolean initialTargetRequired() { return false; }

    private static boolean sameColumn(BlockPos first, BlockPos second) {
        return first.getX() == second.getX() && first.getZ() == second.getZ();
    }

    public static double landingRisk(Sensors sensors, HunterSettings settings) {
        return BARITONE_LANDING_BLOCKS + TARGET_MARGIN_BLOCKS + Math.hypot(sensors.velocityX(), sensors.velocityZ()) * settings.integer("native-retarget-min-ticks");
    }

    @Override
    public String retargetReason(TickContext ctx, BlockPos desired, double heading) {
        if (commandState().commanded() == null) return "TRAIL_INITIAL";
        boolean moved = !sameColumn(desired, commandState().commanded()) || desired.getY() >= commandState().commanded().getY() + HunterAirApproach.RETARGET_HEIGHT;
        if (ctx.sensors().onGround()) return moved && !plan().baritone().ownsFlight(commandState().commanded()) ? "TRAIL_RESTART" : null;
        if (!retargets().spaced(ctx.tick())) return null;
        if (deviationFromCommanded(desired) < MIN_TARGET_CHANGE_BLOCKS) return null;
        Sensors sensors = ctx.sensors();
        double landingRisk = landingRisk(sensors, settings());
        double distance = distanceToCommanded(sensors);
        if (distance <= landingRisk && deviationFromCommanded(desired) >= MIN_TARGET_CHANGE_BLOCKS)
            return "TRAIL_ADVANCED";
        if (turnTo(heading) > settings().decimal("native-turn-angle") && retargets().elapsed(ctx.tick(), HEADING_TURN_TICKS)) return "HEADING_TURN";
        return leavesTrail(sensors) ? "TRAIL_TURNED" : null;
    }

    private boolean leavesTrail(Sensors sensors) {
        HunterGrid grid = route.runtime().regions().grid();
        if (grid == null) return false;
        BlockPos goal = commandState().commanded();
        double goalX = goal.getX() + 0.5;
        double goalZ = goal.getZ() + 0.5;
        int steps = Math.max(1, (int) Math.ceil(Math.hypot(goalX - sensors.x(), goalZ - sensors.z()) / TRAIL_SAMPLE_BLOCKS));
        for (int step = 0; step <= steps; step++) {
            double x = sensors.x() + (goalX - sensors.x()) * step / steps;
            double z = sensors.z() + (goalZ - sensors.z()) * step / steps;
            long cell = HunterCell.key((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4);
            if (route.navigation().knowledge(grid, route.session().dimension(), cell).state() == HunterCellKnowledge.State.OUTSIDE) return true;
        }
        return false;
    }
}
