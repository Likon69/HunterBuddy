package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class HunterResumeTakeoff extends Action {
    private final HunterNativeCourse course;

    public HunterResumeTakeoff(HunterNativeCourse course) {
        super("resume-takeoff");
        this.course = course;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        course.flightState().resumeTakeoff();
        return Success.INSTANCE;
    }
}
