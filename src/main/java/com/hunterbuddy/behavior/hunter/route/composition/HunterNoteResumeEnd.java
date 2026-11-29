package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.resume.HunterResumeOutcome;

public final class HunterNoteResumeEnd extends Action {
    private final HunterRoute route;

    public HunterNoteResumeEnd(HunterRoute route) {
        super("note-resume-end");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        if (route.runState().end() == null) route.runState().finishRun(new HunterRouteEnd(HunterRouteEnd.Kind.RESUMED, "resumed after disconnection: " + HunterResumeOutcome.reason()));
        return Success.INSTANCE;
    }
}
