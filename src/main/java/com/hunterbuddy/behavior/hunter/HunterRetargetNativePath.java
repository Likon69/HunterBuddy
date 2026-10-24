package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;
import net.minecraft.util.math.BlockPos;

public final class HunterRetargetNativePath extends Action {
    private static final int PENDING_LIMIT = 20;
    private final HunterNativeCourse course;
    private final boolean exactTarget;

    public HunterRetargetNativePath(HunterNativeCourse course) {
        this(course, false);
    }

    HunterRetargetNativePath(HunterNativeCourse course, boolean exactTarget) {
        super("retarget-native-path");
        this.course = course;
        this.exactTarget = exactTarget;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            BlockPos desired = course.destination.get();
            if (desired == null) return fail(FailureCode.NO_OPTION, "native flight target missing");
            double heading = Math.atan2(desired.getZ() - ctx.sensors().z(), desired.getX() - ctx.sensors().x());
            double turn = Math.abs(Math.toDegrees(Math.atan2(Math.sin(heading - course.commandedHeading), Math.cos(heading - course.commandedHeading))));
            String reason = exactTarget && !course.commanded.equals(desired) ? "AIR_APPROACH"
                : course.pendingReason != null || course.commanded.equals(desired) ? null
                : HunterNativeCourse.retargetReason(Math.hypot(course.commanded.getX() - ctx.sensors().x(), course.commanded.getZ() - ctx.sensors().z()), turn,
                    course.settings.decimal("native-advance-distance"), course.settings.decimal("native-turn-angle"));
            if (reason != null) {
                course.commanded = desired.toImmutable();
                course.commandedHeading = heading;
                course.pendingReason = reason;
                course.pendingTicks = 0;
                ctx.bb().set(ctx.owner(), HunterNativeCourse.DESTINATION, course.commanded);
            }
            if (course.pendingReason != null) {
                boolean applied = course.plan.baritone.ownsFlight(course.commanded);
                if (applied || course.pendingTicks++ >= PENDING_LIMIT) {
                    course.log.accept("NATIVE_PATH_TO reason=" + course.pendingReason + " target=" + course.commanded.toShortString()
                        + " travelledSincePrevious=" + course.flightDistance.command() + (applied ? "" : " applied=false"));
                    course.pendingReason = null;
                    course.pendingTicks = 0;
                }
            }
            return new Running("watching native flight target");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(exactTarget ? FailureCode.REFUSED : FailureCode.FAULT, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
