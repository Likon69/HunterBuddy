package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.nodes.RecordFailure;

public final class HunterNoteNativeFailure extends Action {
    private final HunterNativeCourse course;

    public HunterNoteNativeFailure(HunterNativeCourse course) {
        super("note-native-failure");
        this.course = course;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            var failure = RecordFailure.recorded(ctx, HunterNativeCourse.FAILURE);
            course.failureCode = failure == null ? FailureCode.FAULT : failure.code();
            course.failureReason = failure == null ? "no recorded native failure" : failure.reason();
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.FAULT, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
