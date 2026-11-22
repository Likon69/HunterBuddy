package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import net.minecraft.util.math.BlockPos;

public final class HunterAimLandingFloor extends Action {
    private final HunterNativeCourse course;

    public HunterAimLandingFloor(HunterNativeCourse course) {
        super("aim-landing-floor");
        this.course = course;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            BlockPos landing = course.plan().course().landing();
            if (landing == null) return fail(FailureCode.NO_OPTION, "no accepted landing floor");
            course.flightState().noteLaunched();
            ctx.bb().set(ctx.owner(), HunterNativeCourse.destinationKey(), landing);
            course.log().accept("NATIVE_LANDING_FLOOR distance=" + Math.round(course.plan().distance(landing)));
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.FAULT, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
