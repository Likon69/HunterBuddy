package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.flight.following.HunterTrailCourse;

public final class HunterAwaitTrailGoal extends Action {
    private final HunterTrailCourse course;

    public HunterAwaitTrailGoal(HunterTrailCourse course) {
        super("await-trail-goal");
        this.course = course;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected void onActionStart(TickContext ctx) { course.markCommandStale(); }

    @Override
    protected NodeResult onActionTick(TickContext ctx) { return new Running("waiting for a commanded trail goal; Baritone keeps its own flight"); }
}
