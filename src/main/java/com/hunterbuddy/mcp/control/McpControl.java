package com.hunterbuddy.mcp.control;

import java.util.function.LongSupplier;

public final class McpControl {
    public interface Owner {
        boolean pause();
        void clear();
        void resume();
        void expired(String reason);
    }
    private final Owner owner;
    private final LongSupplier clock;
    private volatile long lastCall;
    private boolean taken;
    private boolean pausedByUs;

    public McpControl(Owner owner, LongSupplier clock) { this.owner = owner; this.clock = clock; }
    public void touch() { lastCall = clock.getAsLong(); }
    public boolean taken() { return taken; }
    public void require() { if (!taken) throw new IllegalArgumentException("control not taken"); }
    public void take() {
        touch();
        if (taken) return;
        pausedByUs = owner.pause() || pausedByUs;
        try { owner.clear(); taken = true; }
        catch (RuntimeException error) { if (pausedByUs) owner.resume(); pausedByUs = false; throw error; }
    }
    public void release(String reason) {
        if (!taken) return;
        owner.clear();
        taken = false;
        try {
            if (pausedByUs) { owner.resume(); pausedByUs = false; }
            owner.expired(reason);
        } catch (RuntimeException error) { owner.expired(reason + " resume refused: " + error.getMessage()); throw error; }
    }
    public void tick(boolean connected, boolean alive) {
        if (!taken) return;
        if (!connected) release("disconnected");
        else if (!alive) release("dead");
        else if (clock.getAsLong() - lastCall >= java.util.concurrent.TimeUnit.SECONDS.toNanos(120)) release("idle timeout");
    }
}
