package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import java.util.concurrent.CompletableFuture;

public final class HunterRestorePilotState extends Action {
    private final HunterRoute route;
    private CompletableFuture<HunterPilotState> loading;

    public HunterRestorePilotState(HunterRoute route) {
        super("restore-pilot-state");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (route.runtime.world().server().isEmpty()) return new Running("waiting for hunter server binding");
            if (loading == null) {
                try { loading = route.runtime.found().loading(); }
                catch (RuntimeException ex) {
                    route.runtime.log("PILOT_STATE_UNREADABLE reason=" + ex.getMessage());
                    loading = CompletableFuture.completedFuture(new HunterPilotState());
                }
            }
            if (!route.memoryLoaded() || !HunterPerceptionLog.ready("RESTORE_READY", loading.isDone())) return new Running("waiting for hunter pilot state and memory");
            HunterPilotState state;
            try { state = loading.join(); }
            catch (RuntimeException ex) {
                route.runtime.log("PILOT_STATE_UNREADABLE reason=" + ex.getMessage());
                state = new HunterPilotState();
            }
            if (HunterPerceptionLog.enabled()) HunterPerceptionLog.async(route.dimension(), "RESTORED_PILOT", state);
            route.restore(state);
            if (HunterPerceptionLog.enabled()) HunterPerceptionLog.async(route.dimension(), "RESTORED_ROUTE", route.perceptionState());
            route.regear.restore(ctx, state.regearReset());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
