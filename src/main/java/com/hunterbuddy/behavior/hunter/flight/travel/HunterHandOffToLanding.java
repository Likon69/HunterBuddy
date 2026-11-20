package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class HunterHandOffToLanding extends Action {
    private final HunterNativeCourse course;

    public HunterHandOffToLanding(HunterNativeCourse course) {
        super("hand-off-to-landing");
        this.course = course;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            course.flightState().noteLaunched();
            course.log().accept("NATIVE_LANDING_HANDOFF distance=" + course.plan().distance(course.plan().course().destination()));
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.FAULT, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
