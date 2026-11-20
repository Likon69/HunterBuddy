package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterNoteTakeoffStuck extends Action {
    private final HunterNativeCourse course;

    public HunterNoteTakeoffStuck(HunterNativeCourse course) {
        super("note-takeoff-stuck");
        this.course = course;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            course.log().accept("TAKEOFF_STUCK attempts=" + course.takeoffState().takeoffAttempts() + " exit=" + course.stuckExit() + " reason=" + course.stuckReason());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.FAULT, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
