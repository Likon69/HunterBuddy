package com.hunterbuddy.behavior.nodes.lifecycle;

import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import java.util.Objects;
import java.util.function.Function;

public final class SetValue<T> extends Node {
    private final Key<T> key;
    private final Function<TickContext, T> value;

    public SetValue(Key<T> key, Function<TickContext, T> value) {
        super("set(" + key.name() + ")");
        this.key = Objects.requireNonNull(key);
        this.value = Objects.requireNonNull(value);
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        ctx.bb().set(ctx.owner(), key, value.apply(ctx));
        return Success.INSTANCE;
    }
}
