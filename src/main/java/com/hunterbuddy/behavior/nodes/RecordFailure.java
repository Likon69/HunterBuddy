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
    protected void onStart(TickContext ctx) {
        ctx.bb().remove(ctx.owner(), key);
        ctx.bb().remove(ctx.owner(), typedKey(key));
    }

    public static Failure recorded(TickContext ctx, Key<String> key) {
        return ctx.bb().get(ctx.owner(), typedKey(key)).orElse(null);
    }

    private static Key<Failure> typedKey(Key<String> key) {
        return new Key<>(key.name() + "-typed", Failure.class, key.scope(), false);
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        NodeResult result = child().execute(ctx);
        if (result instanceof Failure failure) {
            ctx.bb().set(ctx.owner(), key, failure.code() + ": " + failure.reason());
            ctx.bb().set(ctx.owner(), typedKey(key), failure);
        }
        return result;
    }
}
