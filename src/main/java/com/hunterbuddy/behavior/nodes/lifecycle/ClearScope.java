package com.hunterbuddy.behavior.nodes.lifecycle;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import java.util.Objects;
import java.util.function.Function;

public final class ClearScope extends Node {
    private final Scope scope;
    private final Function<TickContext, String> owner;

    public ClearScope(Scope scope) {
        this(scope, TickContext::owner);
    }

    public ClearScope(Scope scope, Function<TickContext, String> owner) {
        super("clear(" + scope + ")");
        this.scope = Objects.requireNonNull(scope);
        this.owner = Objects.requireNonNull(owner);
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        ctx.bb().clear(owner.apply(ctx), scope);
        return Success.INSTANCE;
    }
}
