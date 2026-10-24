package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import net.minecraft.util.math.BlockPos;

public final class HunterAimNativePath extends Action {
    private final HunterNativeCourse course;

    public HunterAimNativePath(HunterNativeCourse course) {
        super("aim-native-path");
        this.course = course;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            BlockPos desired = course.destination.get();
            if (desired == null) return fail(FailureCode.NO_OPTION, "native flight target missing");
            course.commanded = desired.toImmutable();
            course.commandedHeading = Math.atan2(desired.getZ() - ctx.sensors().z(), desired.getX() - ctx.sensors().x());
            course.pendingReason = "INITIAL";
            course.retargets.noteSent(ctx.tick());
            ctx.bb().set(ctx.owner(), HunterNativeCourse.DESTINATION, course.commanded);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.FAULT, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
