package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;

final class HunterAwaitTrailGoal extends Action {
    private static final int GOAL_WAIT_TICKS = 600;
    private final HunterTrailCourse course;

    HunterAwaitTrailGoal(HunterTrailCourse course) {
        super("await-trail-goal");
        this.course = course;
        limit(GOAL_WAIT_TICKS);
    }

    @Override
    protected void onActionStart(TickContext ctx) { course.markCommandStale(); }

    @Override
    protected NodeResult onActionTick(TickContext ctx) { return new Running("waiting for a commanded trail goal; Baritone keeps its own flight"); }
}
