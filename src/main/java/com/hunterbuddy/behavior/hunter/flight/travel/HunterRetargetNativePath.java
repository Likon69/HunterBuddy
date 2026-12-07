package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import net.minecraft.util.math.BlockPos;

public class HunterRetargetNativePath extends Action {
    private static final int PENDING_LIMIT = 20;
    private final HunterNativeCourse course;
    private final HunterNativeTargetWait targetWait = new HunterNativeTargetWait();

    public HunterRetargetNativePath(HunterNativeCourse course) {
        super("retarget-native-path");
        this.course = course;
        limit(Integer.MAX_VALUE);
    }

    protected String retargetReason(TickContext ctx, BlockPos desired, double heading) {
        if (course.commandState().pendingReason() != null && !(ctx.sensors().onGround() && !desired.equals(course.commandState().commanded()))) return null;
        return course.retargetReason(ctx, desired, heading);
    }

    protected FailureCode unexpectedFailure() { return FailureCode.FAULT; }

    @Override
    protected void onActionStart(TickContext ctx) { targetWait.reset(); }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            BlockPos desired = course.nextTarget(targetWait);
            if (desired == null) return new Running("waiting for a known-terrain flight target");
            double heading = Math.atan2(desired.getZ() - ctx.sensors().z(), desired.getX() - ctx.sensors().x());
            String reason = retargetReason(ctx, desired, heading);
            if (reason != null) command(ctx, desired, heading, reason);
            if (course.commandState().pendingReason() != null) confirmCommand();
            return new Running("watching native flight target");
        } catch (OperationFailure ex) {
            course.log().accept("NATIVE_TARGET_FAILED code=" + ex.code() + " reason=" + ex.getMessage());
            return fail(ex.code(), ex.getMessage());
        }
        catch (RuntimeException ex) { return fail(unexpectedFailure(), java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private void command(TickContext ctx, BlockPos desired, double heading, String reason) {
        course.commandState().retarget(course, desired, heading, reason);
        course.retargets().noteSent(ctx.tick());
        ctx.bb().set(ctx.owner(), HunterNativeCourse.destinationKey(), course.commandState().commanded());
    }

    private void confirmCommand() {
        boolean applied = course.plan().baritone().ownsFlight(course.commandState().commanded());
        if (!applied && course.commandState().advancePendingTick() < PENDING_LIMIT) return;
        course.log().accept("NATIVE_PATH_TO reason=" + course.commandState().pendingReason() + " target=" + course.commandState().commanded().toShortString()
            + " travelledSincePrevious=" + course.flightDistance().command() + course.commandState().pendingTrace().fields()
                + course.commandState().sendNote().get() + (applied ? "" : " applied=false"));
        course.commandState().confirmCommand();
    }
}
