package com.hunterbuddy.behavior.hunter.memory.session;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import java.util.concurrent.CompletableFuture;

public final class HunterPersistPilotState extends Action {
    private static final int SAVE_INTERVAL_TICKS = 600;

    private final HunterRoute route;
    private CompletableFuture<Void> saving;
    private long attemptedAt;

    public HunterPersistPilotState(HunterRoute route) {
        super("persist-pilot-state");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (!route.session().stateRestored()) return new Running("waiting for hunter pilot state restoration");
            if (saving != null) {
                if (!saving.isDone()) return new Running("saving hunter pilot state");
                try { saving.join(); }
                catch (RuntimeException ex) { route.runtime().log("PILOT_STATE_SAVE_FAILED reason=" + ex.getMessage()); }
                saving = null;
            }
            if (ctx.tick() - attemptedAt >= SAVE_INTERVAL_TICKS) {
                attemptedAt = ctx.tick();
                try { saving = route.runtime().regions().savePilotState(route.sessionKeeper().pilotState()); }
                catch (RuntimeException ex) { route.runtime().log("PILOT_STATE_SAVE_FAILED reason=" + ex.getMessage()); }
            }
            return new Running("saving hunter pilot state periodically");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.FAULT, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
