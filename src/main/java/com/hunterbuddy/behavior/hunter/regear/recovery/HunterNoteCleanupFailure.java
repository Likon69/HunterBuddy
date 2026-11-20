package com.hunterbuddy.behavior.hunter.regear.recovery;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterNoteCleanupFailure extends Action {
    private final HunterRoute route;
    private final String stage;

    public HunterNoteCleanupFailure(HunterRoute route, String stage) {
        super("note-regear-cleanup-failure(" + stage + ")");
        this.route = route;
        this.stage = stage;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            route.regear().releaseTool();
            route.runtime().log("REGEAR_CLEANUP_FAILED stage=" + stage + " reason=" + route.runState().failure(ctx));
            route.regear().save(ctx, "cleanup-failed-" + stage);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
