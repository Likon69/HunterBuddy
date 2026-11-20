package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class HunterEndTakeoffStuck extends Action {
    private final HunterNativeCourse course;
    private final boolean stopping;

    public HunterEndTakeoffStuck(HunterNativeCourse course, boolean stopping) {
        super(stopping ? "stop-after-takeoff-stuck" : "resume-after-stuck-pillar");
        this.course = course;
        this.stopping = stopping;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (stopping) {
                course.takeoffState().stop();
                course.log().accept("TAKEOFF_STUCK_STOP reason=" + course.stuckReason());
            } else {
                course.resumeAfterPillar();
                course.log().accept("TAKEOFF_STUCK_PILLARED resuming takeoff");
            }
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.FAULT, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
