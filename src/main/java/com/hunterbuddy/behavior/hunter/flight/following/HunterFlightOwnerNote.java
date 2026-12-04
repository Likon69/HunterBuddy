package com.hunterbuddy.behavior.hunter.flight.following;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import net.minecraft.util.math.BlockPos;

final class HunterFlightOwnerNote {
    private static final int REPEAT_TICKS = 200;

    private final HunterRoute route;
    private String last = "";
    private long lastTick = Long.MIN_VALUE;

    HunterFlightOwnerNote(HunterRoute route) { this.route = route; }

    void note(Sensors sensors, BlockPos commanded) {
        if (!sensors.gliding()) { last = ""; return; }
        BlockPos goal = route.baritone().elytraDestination();
        String line = "FLIGHT_OWNER owner=" + route.outputs().elytraOwner() + " ownsFlight=" + (commanded != null && route.baritone().ownsFlight(commanded))
            + " baritoneGoal=" + (goal == null ? "none" : goal.getX() + "," + goal.getY() + "," + goal.getZ());
        long tick = route.runState().clockTick();
        if (line.equals(last) && tick - lastTick < REPEAT_TICKS) return;
        last = line;
        lastTick = tick;
        route.runtime().log(line);
    }
}
