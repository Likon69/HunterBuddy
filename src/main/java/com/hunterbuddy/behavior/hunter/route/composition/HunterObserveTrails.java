package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterMemory;
import java.util.Objects;
import java.util.function.Supplier;

public final class HunterObserveTrails extends Action {
    private static final Key<HunterMemory> MEMORY = new Key<>("hunter-memory", HunterMemory.class, Scope.OWNER, false);
    private final Supplier<HunterRuntime> runtime;
    private long observed;

    public HunterObserveTrails(Supplier<HunterRuntime> runtime) {
        super("observe-trails");
        this.runtime = runtime;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterRuntime current = runtime.get();
            current.tick(ctx.tick());
            if (current.regions().memory() != null) ctx.bb().set(ctx.owner(), MEMORY, current.regions().memory());
            ctx.bb().set(ctx.owner(), TickContext.CURRENT_TARGET, current.status());
            if (current.chunks().observed() > observed) {
                observed = current.chunks().observed();
                ctx.progress("hunter received chunks=" + observed);
            }
            return new Running(current.status());
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
