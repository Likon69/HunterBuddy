package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.nodes.recovery.RecordFailure;

public final class HunterNoteNativeFailure extends Action {
    private final HunterNativeCourse course;

    public HunterNoteNativeFailure(HunterNativeCourse course) {
        super("note-native-failure");
        this.course = course;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            var failure = RecordFailure.recorded(ctx, HunterNativeCourse.failureKey());
            course.flightState().noteFailure(failure);
            course.judgeRelaunch(ctx.sensors());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.FAULT, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
