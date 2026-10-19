package com.hunterbuddy.behavior.nodes;

import com.hunterbuddy.behavior.core.Decorator;
import com.hunterbuddy.behavior.core.Failure;
import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.TickContext;
import java.util.Objects;

public final class RecordFailure extends Decorator {
    private final Key<String> key;

    public RecordFailure(Key<String> key, Node child) {
        super("record-failure(" + key.name() + ")", child);
        this.key = Objects.requireNonNull(key);
    }

    @Override
    protected void onStart(TickContext ctx) { ctx.bb().remove(ctx.owner(), key); }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        NodeResult result = child().execute(ctx);
        if (result instanceof Failure failure) ctx.bb().set(ctx.owner(), key, failure.code() + ": " + failure.reason());
        return result;
    }
}
