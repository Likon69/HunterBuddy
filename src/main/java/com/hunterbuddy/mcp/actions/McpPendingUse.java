package com.hunterbuddy.mcp.actions;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

public final class McpPendingUse {
    private final LongSupplier clock;
    private CompletableFuture<JsonObject> pending;
    private Supplier<JsonObject> action;
    private int ticks;
    private long deadline;
    public McpPendingUse(LongSupplier clock) { this.clock = clock; }
    public boolean active() { return pending != null; }
    public CompletableFuture<JsonObject> start(Runnable aim, Supplier<JsonObject> action) {
        if (active()) throw new IllegalArgumentException("use already pending");
        aim.run(); this.action = action; ticks = 2; deadline = clock.getAsLong() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
        pending = new CompletableFuture<>(); return pending;
    }
    public void tick() {
        if (!active()) return;
        if (clock.getAsLong() >= deadline) { cancel("aim confirmation timeout"); return; }
        if (--ticks > 0) return;
        var response = pending; var perform = action; pending = null; action = null;
        try { response.complete(perform.get()); }
        catch (RuntimeException error) { response.completeExceptionally(error); }
    }
    public void cancel(String reason) {
        fail(new IllegalArgumentException(reason));
    }
    public void fail(RuntimeException error) {
        if (!active()) return;
        var response = pending; pending = null; action = null; response.completeExceptionally(error);
    }
}
