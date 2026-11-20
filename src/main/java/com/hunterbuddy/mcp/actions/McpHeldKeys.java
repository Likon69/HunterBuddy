package com.hunterbuddy.mcp.actions;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;

public final class McpHeldKeys {
    private final BiConsumer<String, Boolean> setter;
    private Set<String> pressed = Set.of();
    private int remaining;
    private CompletableFuture<JsonObject> moving;
    public McpHeldKeys(BiConsumer<String, Boolean> setter) { this.setter = setter; }
    public CompletableFuture<JsonObject> start(List<String> keys, int ticks) {
        if (ticks < 1 || ticks > 100) throw new IllegalArgumentException("invalid ticks");
        clear(); pressed = Set.copyOf(keys); remaining = ticks;
        try { pressed.forEach(key -> setter.accept(key, true)); }
        catch (RuntimeException error) { clear(); throw error; }
        moving = new CompletableFuture<>(); return moving;
    }
    public void tick() {
        if (remaining > 0 && --remaining == 0) {
            var done = moving; moving = null; releaseKeys();
            JsonObject result = new JsonObject(); result.addProperty("state", "done"); done.complete(result);
        }
    }
    private void releaseKeys() { pressed.forEach(key -> setter.accept(key, false)); pressed = Set.of(); }
    public void clear() {
        remaining = 0; releaseKeys();
        if (moving != null) { var response = moving; moving = null; response.completeExceptionally(new IllegalArgumentException("movement released")); }
    }
}
