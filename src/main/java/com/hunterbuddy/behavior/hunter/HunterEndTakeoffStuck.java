package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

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
                course.takeoffStopped = true;
                course.log.accept("TAKEOFF_STUCK_STOP reason=" + course.stuckReason());
            } else {
                course.stuckPillared = true;
                course.takeoffAttempts = 0;
                course.failureCode = null;
                course.failureReason = null;
                course.log.accept("TAKEOFF_STUCK_PILLARED resuming takeoff");
            }
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.FAULT, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
