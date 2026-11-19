package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import net.minecraft.util.math.BlockPos;

public final class HunterAimNativePath extends Action {
    private final HunterNativeCourse course;
    private final HunterNativeTargetWait targetWait = new HunterNativeTargetWait();

    public HunterAimNativePath(HunterNativeCourse course) {
        super("aim-native-path");
        this.course = course;
    }

    @Override
    protected void onActionStart(TickContext ctx) { targetWait.reset(); }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            BlockPos desired = course.nextTarget(targetWait);
            if (desired == null) return course.initialTargetRequired()
                ? new Running("waiting for the first known-terrain flight target") : Success.INSTANCE;
            double heading = Math.atan2(desired.getZ() - ctx.sensors().z(), desired.getX() - ctx.sensors().x());
            course.pendingTrace = HunterNativePathTrace.capture(course, heading);
            course.commanded = desired.toImmutable();
            course.commandedHeading = heading;
            course.pendingReason = "INITIAL";
            course.retargets.noteSent(ctx.tick());
            ctx.bb().set(ctx.owner(), HunterNativeCourse.DESTINATION, course.commanded);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.FAULT, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
