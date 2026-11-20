package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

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
