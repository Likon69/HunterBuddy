package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.nodes.BaritoneElytraFollow;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Guard;
import com.hunterbuddy.behavior.nodes.ReactiveSelector;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

final class HunterTrailCourse extends HunterNativeCourse {
    static final double BARITONE_LANDING_BLOCKS = 48;
    private static final double TARGET_MARGIN_BLOCKS = 16;
    private static final double MIN_TARGET_CHANGE_BLOCKS = 8;
    private static final int TRAIL_UPDATE_TICKS = 100;
    private BlockPos staleCommand;
    private final HunterRoute route;

    HunterTrailCourse(HunterRoute route, FlightPlan plan, Supplier<BlockPos> destination) {
        super(plan, route.settings, destination, route.runtime::log, route.flightDistance);
        this.route = route;
    }

    @Override
    Node flight() {
        Condition commandCurrent = new Condition("trail goal commanded", sensors -> commandCurrent());
        return new ReactiveSelector("trail-flight",
            new Guard(commandCurrent, new BaritoneElytraFollow(DESTINATION, plan.baritone, plan.outputs, this::noteAirborne, route::frontierChosen)),
            new Guard(commandCurrent.not(), new HunterAwaitTrailGoal(this)));
    }

    void markCommandStale() { staleCommand = commanded; }

    @Override
    String selectionTrace() {
        HunterSelectionPlan selected = route.selection.plan();
        return selected == null ? "none" : (selected.index() + 1) + "/" + selected.steps().size() + ":" + selected.vertex();
    }

    private boolean commandCurrent() {
        BlockPos goal = destination.get();
        return goal != null && (goal.equals(commanded) || !Objects.equals(commanded, staleCommand));
    }

    @Override
    BlockPos nextTarget(HunterNativeTargetWait wait) { return destination.get(); }

    @Override
    boolean initialTargetRequired() { return false; }

    private static boolean sameColumn(BlockPos first, BlockPos second) {
        return first.getX() == second.getX() && first.getZ() == second.getZ();
    }

    static double landingRisk(Sensors sensors, HunterSettings settings) {
        return BARITONE_LANDING_BLOCKS + TARGET_MARGIN_BLOCKS + Math.hypot(sensors.velocityX(), sensors.velocityZ()) * settings.integer("native-retarget-min-ticks");
    }

    @Override
    String retargetReason(TickContext ctx, BlockPos desired, double heading) {
        if (commanded == null) return "TRAIL_INITIAL";
        boolean moved = !sameColumn(desired, commanded) || desired.getY() >= commanded.getY() + HunterAirApproach.RETARGET_HEIGHT;
        if (ctx.sensors().onGround() && moved) return "TRAIL_RESTART";
        if (!retargets.spaced(ctx.tick())) return null;
        if (moved && retargets.elapsed(ctx.tick(), TRAIL_UPDATE_TICKS)) return "TRAIL_UPDATE";
        if (deviationFromCommanded(desired) < MIN_TARGET_CHANGE_BLOCKS) return null;
        Sensors sensors = ctx.sensors();
        double landingRisk = landingRisk(sensors, settings);
        double distance = distanceToCommanded(sensors);
        if (distance <= landingRisk && deviationFromCommanded(desired) >= MIN_TARGET_CHANGE_BLOCKS)
            return "TRAIL_ADVANCED";
        return super.retargetReason(ctx, desired, heading);
    }
}
