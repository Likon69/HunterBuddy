package com.hunterbuddy.mcp.tests;

import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterLogBuffer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import com.hunterbuddy.mcp.game.McpCoords;

public final class McpWaits implements AutoCloseable {
    private static final List<String> CONDITIONS = List.of("log_contains", "log_contains_any", "action_is", "reason_contains", "goal_within_chunks", "order_state");
    private static final class Wait {
        final JsonObject condition;
        final long from;
        final long expires;
        long cursor;
        JsonObject result = state("pending");
        final CompletableFuture<JsonObject> completed = new CompletableFuture<>();
        CompletableFuture<JsonObject> reader;
        Wait(JsonObject condition, long from, long expires) { this.condition = condition; this.from = from; this.cursor = from; this.expires = expires; }
    }
    private final Map<String, Wait> waits = new LinkedHashMap<>();

    public synchronized String start(JsonObject condition, long from, int seconds) {
        if (condition.size() != 1 || !CONDITIONS.contains(condition.keySet().iterator().next())) throw new IllegalArgumentException("one supported condition required");
        String name = condition.keySet().iterator().next();
        if (name.equals("goal_within_chunks")) {
            if (!condition.get(name).isJsonPrimitive() || !condition.getAsJsonPrimitive(name).isNumber()
                || !Double.isFinite(condition.get(name).getAsDouble()) || condition.get(name).getAsDouble() < 0) throw new IllegalArgumentException("invalid goal distance");
        } else if (name.equals("log_contains_any")) {
            if (!condition.get(name).isJsonArray() || condition.getAsJsonArray(name).isEmpty() || condition.getAsJsonArray(name).size() > 8) throw new IllegalArgumentException("one to eight patterns required");
            for (var pattern : condition.getAsJsonArray(name)) {
                if (!pattern.isJsonPrimitive() || !pattern.getAsJsonPrimitive().isString() || pattern.getAsString().isBlank()) throw new IllegalArgumentException("pattern text required");
            }
        } else {
            boolean invalidConditionText = (!condition.get(name).isJsonPrimitive() || !condition.getAsJsonPrimitive(name).isString()
                || condition.get(name).getAsString().isBlank());
            if (invalidConditionText) throw new IllegalArgumentException("condition text required");
        }
        if (from < 0 || from > HunterLogBuffer.get().next()) throw new IllegalArgumentException("invalid log cursor");
        if (seconds < 0 || seconds > 600) throw new IllegalArgumentException("invalid expiry");
        if (waits.values().stream().filter(wait -> wait.result.get("state").getAsString().equals("pending")).count() >= 8) throw new IllegalArgumentException(
            "eight active waits maximum");
        while (waits.size() >= 64) {
            String oldest = waits.entrySet().stream().filter(entry -> !entry.getValue().result.get("state").getAsString().equals("pending")).map(Map.Entry::
                getKey).findFirst().orElseThrow();
            waits.remove(oldest);
        }
        String id = UUID.randomUUID().toString();
        waits.put(id, new Wait(condition.deepCopy(), from, System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds)));
        return id;
    }

    public synchronized CompletableFuture<JsonObject> result(String id) {
        Wait wait = get(id);
        if (!pending(wait)) return CompletableFuture.completedFuture(wait.result.deepCopy());
        if (wait.reader != null && !wait.reader.isDone()) return wait.reader;
        CompletableFuture<JsonObject> response = new CompletableFuture<>();
        wait.completed.thenAccept(result -> response.complete(result.deepCopy()));
        wait.reader = response.completeOnTimeout(state("pending"), 8, TimeUnit.SECONDS);
        return wait.reader;
    }

    public synchronized JsonObject cancel(String id) {
        Wait wait = get(id);
        if (pending(wait)) finish(wait, state("cancelled"));
        return wait.result.deepCopy();
    }

    public synchronized boolean pending() { return waits.values().stream().anyMatch(McpWaits::pending); }

    public synchronized void tick(JsonObject sample, McpCoords coords) {
        for (Wait wait : waits.values()) {
            if (!pending(wait)) continue;
            if (System.nanoTime() >= wait.expires) { finish(wait, state("expired")); continue; }
            if (!wait.condition.has("log_contains") && !wait.condition.has("log_contains_any")) {
                if (matches(wait.condition, sample)) {
                    JsonObject result = state("met");
                    result.addProperty("number", HunterLogBuffer.get().next());
                    result.addProperty("observedAt", java.time.Instant.now().toString());
                    result.add("event", sample.deepCopy());
                    finish(wait, result);
                }
                continue;
            }
            List<HunterLogBuffer.Entry> lines = HunterLogBuffer.get().next() == wait.cursor ? List.of() : HunterLogBuffer.get().tail(5000, "", wait.cursor);
            if (!lines.isEmpty() && lines.getFirst().number() > wait.cursor + 1) {
                JsonObject result = state("expired");
                result.addProperty("reason", "log history gap");
                finish(wait, result);
                continue;
            }
            if (!lines.isEmpty()) wait.cursor = lines.getLast().number();
            List<String> patterns = wait.condition.has("log_contains") ? List.of(wait.condition.get("log_contains").getAsString())
                : wait.condition.getAsJsonArray("log_contains_any").asList().stream().map(pattern -> pattern.getAsString()).toList();
            for (HunterLogBuffer.Entry entry : lines) {
                String text = coords.text(entry.text(), entry.dimension());
                String matched = patterns.stream().filter(text::contains).findFirst().orElse(null);
                if (matched != null) {
                    JsonObject result = state("met");
                    result.addProperty("number", entry.number());
                    result.addProperty("event", text);
                    result.addProperty("matched", matched);
                    finish(wait, result);
                    break;
                }
            }
        }
    }

    private static boolean matches(JsonObject condition, JsonObject sample) {
        String name = condition.keySet().iterator().next();
        String field = switch (name) {
            case "action_is" -> "action";
            case "reason_contains" -> "reason";
            case "order_state" -> "order";
            default -> "goalDistanceChunks";
        };
        if (!sample.has(field) || sample.get(field).isJsonNull()) return false;
        if (name.equals("goal_within_chunks")) return sample.get(field).getAsDouble() <= condition.get(name).getAsDouble();
        String value = sample.get(field).getAsString();
        return name.equals("action_is") ? value.equals(condition.get(name).getAsString()) : value.contains(condition.get(name).getAsString());
    }

    private Wait get(String id) {
        Wait wait = waits.get(id);
        if (wait == null) throw new IllegalArgumentException("unknown wait id");
        return wait;
    }
    private static boolean pending(Wait wait) { return wait.result.get("state").getAsString().equals("pending"); }
    private static JsonObject state(String value) { JsonObject result = new JsonObject(); result.addProperty("state", value); return result; }
    private static void finish(Wait wait, JsonObject result) { wait.result = result; wait.completed.complete(result); }
    public synchronized void close() { waits.values().stream().filter(McpWaits::pending).forEach(wait -> finish(wait, state("cancelled"))); }
}

