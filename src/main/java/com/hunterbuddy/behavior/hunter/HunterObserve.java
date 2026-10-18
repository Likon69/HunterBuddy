package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Scope;
import com.hunterbuddy.behavior.core.TickContext;
import java.util.function.Supplier;

public final class HunterObserve extends Node {
    private static final Key<HunterMemory> MEMORY = new Key<>("hunter-memory", HunterMemory.class, Scope.OWNER, false);
    private final Supplier<HunterRuntime> runtime;
    private long observed;

    public HunterObserve(Supplier<HunterRuntime> runtime) {
        super("hunter-shadow-observe");
        this.runtime = runtime;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        HunterRuntime current = runtime.get();
        current.tick(ctx.tick());
        if (current.memory() != null) ctx.bb().set(ctx.owner(), MEMORY, current.memory());
        ctx.bb().set(ctx.owner(), TickContext.CURRENT_TARGET, current.status());
        if (current.observed() > observed) {
            observed = current.observed();
            ctx.progress("hunter received chunks=" + observed);
        }
        return new Running(current.status());
    }
}
