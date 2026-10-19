package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterNoteNativeFailure extends Action {
    private final HunterNativeCourse course;

    public HunterNoteNativeFailure(HunterNativeCourse course) {
        super("note-native-failure");
        this.course = course;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            String recorded = ctx.bb().get(ctx.owner(), HunterNativeCourse.FAILURE).orElse("FAULT: no recorded native failure");
            int separator = recorded.indexOf(": ");
            FailureCode code;
            try {
                if (separator < 1 || separator + 2 >= recorded.length()) throw new IllegalArgumentException();
                code = FailureCode.valueOf(recorded.substring(0, separator));
            } catch (IllegalArgumentException ex) {
                course.failureCode = FailureCode.FAULT;
                course.failureReason = "unreadable native failure: " + recorded;
                return Success.INSTANCE;
            }
            course.failureCode = code;
            course.failureReason = recorded.substring(separator + 2);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.FAULT, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
