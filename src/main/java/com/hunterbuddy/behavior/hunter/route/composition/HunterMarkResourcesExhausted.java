package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import java.util.function.Supplier;

public final class HunterMarkResourcesExhausted extends Action {
    private final HunterRoute route;
    private final Supplier<String> reason;

    public HunterMarkResourcesExhausted(HunterRoute route, Supplier<String> reason) {
        super("mark-resources-exhausted");
        this.route = route;
        this.reason = reason;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            route.runState().finishRun(new HunterRouteEnd(HunterRouteEnd.Kind.NO_RESOURCES, java.util.Objects.requireNonNullElse(reason.get(), "resources exhausted")));
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
