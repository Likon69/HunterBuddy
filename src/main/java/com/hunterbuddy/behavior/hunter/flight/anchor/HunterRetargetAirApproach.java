package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterNativeCourse;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterRetargetNativePath;
import net.minecraft.util.math.BlockPos;

public final class HunterRetargetAirApproach extends HunterRetargetNativePath {
    private static final String AIR_APPROACH = "AIR_APPROACH";
    private final HunterNativeCourse course;

    public HunterRetargetAirApproach(HunterNativeCourse course) {
        super(course);
        this.course = course;
    }

    @Override
    protected String retargetReason(TickContext ctx, BlockPos desired, double heading) {
        boolean due = course.retargets().airApproachDue(course.turnTo(heading), course.deviationFromCommanded(desired), ctx.tick());
        return due ? AIR_APPROACH : null;
    }

    @Override
    protected FailureCode unexpectedFailure() { return FailureCode.REFUSED; }
}
