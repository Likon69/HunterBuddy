package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.TickContext;
import net.minecraft.util.math.BlockPos;

final class HunterRetargetAirApproach extends HunterRetargetNativePath {
    private static final String AIR_APPROACH = "AIR_APPROACH";
    private final HunterNativeCourse course;

    HunterRetargetAirApproach(HunterNativeCourse course) {
        super(course);
        this.course = course;
    }

    @Override
    protected String retargetReason(TickContext ctx, BlockPos desired, double heading) {
        return course.commanded.equals(desired) ? null : AIR_APPROACH;
    }

    @Override
    protected FailureCode unexpectedFailure() { return FailureCode.REFUSED; }
}
