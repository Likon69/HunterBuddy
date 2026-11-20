package com.hunterbuddy.behavior.nodes.flow;

import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import java.util.Objects;
import java.util.function.Supplier;

public final class Subtree extends Decorator {
    public Subtree(String name, Supplier<? extends Node> factory) {
        super(name, Objects.requireNonNull(factory).get());
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        return child().execute(ctx);
    }
}
