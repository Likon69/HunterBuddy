package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class HunterRelaunchNativeFlight extends Action {
    private final HunterNativeCourse course;

    public HunterRelaunchNativeFlight(HunterNativeCourse course) {
        super("relaunch-native-flight");
        this.course = course;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        course.relaunch();
        return Success.INSTANCE;
    }
}
