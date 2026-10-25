package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import net.minecraft.util.math.BlockPos;

public final class HunterBeginTakeoffRetry extends Action {
    private final HunterNativeCourse course;

    public HunterBeginTakeoffRetry(HunterNativeCourse course) {
        super("begin-takeoff-retry");
        this.course = course;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        course.takeoffPlatform = new BlockPos(ctx.sensors().feetX(), ctx.sensors().feetY() - 1, ctx.sensors().feetZ());
        course.takeoffPillarY = ctx.sensors().feetY() + HunterNativeCourse.TAKEOFF_PILLAR_BLOCKS;
        course.takeoffAttempts++;
        course.log.accept("FLIGHT_RETRY reason=takeoff-failed attempt=" + course.takeoffAttempts);
        return Success.INSTANCE;
    }
}
