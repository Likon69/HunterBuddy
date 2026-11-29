package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import net.minecraft.util.math.BlockPos;

public final class HunterBeginTakeoffRetry extends Action {
    private final HunterNativeCourse course;

    public HunterBeginTakeoffRetry(HunterNativeCourse course) {
        super("begin-takeoff-retry");
        this.course = course;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        course.takeoffState().beginRetry(ctx);
        course.portalTakeoff().noteHandoffFailed(ctx.sensors());
        course.log().accept("FLIGHT_RETRY reason=takeoff-failed attempt=" + course.takeoffState().takeoffAttempts());
        return Success.INSTANCE;
    }
}
