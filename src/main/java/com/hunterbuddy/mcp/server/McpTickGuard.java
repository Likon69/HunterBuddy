package com.hunterbuddy.mcp.server;

import java.util.function.Consumer;

public final class McpTickGuard {
    private final Consumer<String> log;
    private boolean reported;

    public McpTickGuard(Consumer<String> log) { this.log = log; }

    public void run(Runnable tick) {
        try { tick.run(); }
        catch (RuntimeException error) {
            if (reported) return;
            reported = true;
            try { log.accept("tick failed: " + error.getClass().getSimpleName() + ": " + error.getMessage()); }
            catch (RuntimeException ignored) {}
        }
    }
}
