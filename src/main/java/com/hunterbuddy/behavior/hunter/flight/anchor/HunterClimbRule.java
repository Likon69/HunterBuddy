package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.OptionalInt;
import net.minecraft.util.math.BlockPos;

public final class HunterClimbRule {
    private static final int POINT_HEADROOM = 3;
    private final HunterRoute route;
    private final int netherCeiling;
    private final HunterClimb climb = new HunterClimb();
    private long progressLoggedAt = Long.MIN_VALUE / 2;

    public HunterClimbRule(HunterRoute route, int netherCeiling) {
        this.route = route;
        this.netherCeiling = netherCeiling;
    }

    private record Plan(BlockPos goal, boolean room, int free, int needed) {}

    BlockPos goal(Sensors sensors, BlockPos point, BlockPos carrot, BlockPos commanded) {
        if (!sensors.gliding()) return carrot;
        var world = route.world();
        BlockPos feet = BlockPos.ofFloored(sensors.x(), sensors.y(), sensors.z());
        OptionalInt lavaY = HunterGroundBelow.lavaSurface(world, feet);
        int margin = route.settings().integer("lava-anchor-margin");
        double fall = HunterDropPhysics.predict(sensors).fall();
        long tick = route.runState().clockTick();
        boolean low = HunterClimb.tooLow(feet.getY(), lavaY, margin, fall);
        if (climb.step(tick, feet.getY(), low) == HunterClimb.Event.BLOCKED) {
            route.runtime().log("CLIMB_BLOCKED reason=no-gain feetY=" + feet.getY() + " goalY=" + carrot.getY() + " freeAbove=" + HunterCavity.freeAbove(world, feet, HunterCavity.MAX_HEIGHT)
                + " ticks=" + HunterClimb.BLOCKED_TICKS + " minGain=" + HunterClimb.MIN_GAIN);
        }
        if (low && tick - progressLoggedAt >= HunterClimb.PROGRESS_TICKS) {
            progressLoggedAt = tick;
            route.runtime().log("CLIMB_PROGRESS feetY=" + feet.getY() + " goalY=" + (commanded == null ? carrot.getY() : commanded.getY()) + " lavaGap=" + (feet.getY() - lavaY.getAsInt() - 1)
                + " freeAbove=" + HunterCavity.freeAbove(world, feet, HunterCavity.MAX_HEIGHT) + " gain=" + climb.gain(feet.getY()) + " state=" + (climb.blocked() ? "blocked" : "climbing"));
        }
        if (!climb.climbing()) return carrot;
        Plan plan = plan(sensors, point, feet, lavaY.getAsInt(), margin, fall);
        if (!plan.room()) {
            blockForCeiling(feet, plan);
            return carrot;
        }
        return plan.goal();
    }

    boolean room(Sensors sensors, BlockPos point) {
        var world = route.world();
        BlockPos feet = BlockPos.ofFloored(sensors.x(), sensors.y(), sensors.z());
        OptionalInt lavaY = HunterGroundBelow.lavaSurface(world, feet);
        if (lavaY.isEmpty()) return false;
        Plan plan = plan(sensors, point, feet, lavaY.getAsInt(), route.settings().integer("lava-anchor-margin"), HunterDropPhysics.predict(sensors).fall());
        if (!plan.room()) blockForCeiling(feet, plan);
        return plan.room();
    }

    private Plan plan(Sensors sensors, BlockPos point, BlockPos feet, int lavaY, int margin, double fall) {
        var world = route.world();
        int safeY = HunterGroundBelow.altitudeAboveLava(lavaY, margin, fall);
        int ceiling = route.session().dimension() == HunterDimension.NETHER ? netherCeiling : world.topY() - 1;
        BlockPos goal = HunterClimb.goal(point, sensors.x(), sensors.z(), safeY, ceiling);
        int needed = Math.min(Math.max(0, goal.getY() - feet.getY()), HunterCavity.MAX_HEIGHT);
        int free = HunterCavity.freeAbove(world, feet, needed);
        boolean column = free >= needed;
        boolean pointFree = world.inBounds(goal) && world.loaded(goal) && world.state(goal).getCollisionShape(world.client().world, goal).isEmpty()
            && HunterCavity.freeAbove(world, goal, POINT_HEADROOM) >= POINT_HEADROOM;
        return new Plan(goal, column && pointFree, free, needed);
    }

    private void blockForCeiling(BlockPos feet, Plan plan) {
        if (climb.blocked()) return;
        climb.markBlocked();
        route.runtime().log("CLIMB_BLOCKED reason=ceiling feetY=" + feet.getY() + " goalY=" + plan.goal().getY() + " freeAbove=" + plan.free() + " needed=" + plan.needed());
    }

    boolean blocked() { return climb.blocked(); }

    void restart() { climb.reset(); }
}
