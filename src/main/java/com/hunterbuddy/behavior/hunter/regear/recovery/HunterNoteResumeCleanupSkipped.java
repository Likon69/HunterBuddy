package com.hunterbuddy.behavior.hunter.regear.recovery;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.journal.alerts.HunterAlerts;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import java.util.function.Supplier;

public final class HunterNoteResumeCleanupSkipped extends Action {
    private final HunterRoute route;
    private final Supplier<String> reason;

    public HunterNoteResumeCleanupSkipped(HunterRoute route, Supplier<String> reason) {
        super("note-resume-cleanup-skipped");
        this.route = route;
        this.reason = reason;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        String why = reason.get();
        route.runtime().log("RESUME_CLEANUP skipped reason=" + why);
        HunterAlerts.resumeCleanupSkipped(route.settings(), route.runState().run(), why);
        return Success.INSTANCE;
    }
}
