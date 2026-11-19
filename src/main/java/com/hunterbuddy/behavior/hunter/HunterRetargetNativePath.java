package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;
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
        if (course.pendingReason != null && !(ctx.sensors().onGround() && !desired.equals(course.commanded))) return null;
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
            if (course.pendingReason != null) confirmCommand();
            return new Running("watching native flight target");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(unexpectedFailure(), java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private void command(TickContext ctx, BlockPos desired, double heading, String reason) {
        course.pendingTrace = HunterNativePathTrace.capture(course, heading);
        course.commanded = desired.toImmutable();
        course.commandedHeading = heading;
        course.pendingReason = reason;
        course.pendingTicks = 0;
        course.retargets.noteSent(ctx.tick());
        ctx.bb().set(ctx.owner(), HunterNativeCourse.DESTINATION, course.commanded);
    }

    private void confirmCommand() {
        boolean applied = course.plan.baritone.ownsFlight(course.commanded);
        if (!applied && course.pendingTicks++ < PENDING_LIMIT) return;
        course.log.accept("NATIVE_PATH_TO reason=" + course.pendingReason + " target=" + course.commanded.toShortString()
            + " travelledSincePrevious=" + course.flightDistance.command() + course.pendingTrace.fields() + course.sendNote.get() + (applied ? "" : " applied=false"));
        course.pendingReason = null;
        course.pendingTicks = 0;
    }
}
