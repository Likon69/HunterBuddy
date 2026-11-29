package com.hunterbuddy.mcp.tests;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterLogBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.hunterbuddy.mcp.server.McpBuild;
import com.hunterbuddy.mcp.game.McpCoords;

public final class McpTests {
    private final Path directory;
    private final McpBuild build;
    private final McpCoords coords;
    private JsonObject active;
    private JsonObject finished;

    public McpTests(Path gameDirectory, McpBuild build, McpCoords coords) {
        directory = gameDirectory.resolve("hunterbuddy").resolve("tests");
        this.build = build;
        this.coords = coords;
    }

    public synchronized JsonObject begin(String scenario, JsonObject settings, Consumer<String> mark) {
        shortText(scenario, 256, "scenario");
        if (active != null) throw new IllegalArgumentException("a test is already active");
        JsonObject record = new JsonObject();
        record.addProperty("id", UUID.randomUUID().toString());
        record.addProperty("scenario", coords.relativeCopy().text(scenario, "unknown"));
        record.add("build", build.json());
        record.addProperty("startedAt", Instant.now().toString());
        record.addProperty("from", HunterLogBuffer.get().next());
        record.add("settings", settings);
        record.add("settingsChanged", new JsonArray());
        mark.accept("TEST_BEGIN " + record.get("id").getAsString() + " " + scenario);
        active = record;
        return active.deepCopy();
    }

    public synchronized JsonObject finish(String result, String reason, JsonArray checks, Consumer<String> mark) {
        if (!List.of("passed", "failed", "inconclusive").contains(result)) throw new IllegalArgumentException("invalid test result");
        shortText(reason, 512, "reason");
        if (active == null) throw new IllegalArgumentException("no active test");
        if (finished != null) return finished.deepCopy();
        mark.accept("TEST_END " + active.get("id").getAsString() + " " + result + " " + reason);
        JsonObject record = active.deepCopy();
        McpCoords safe = coords.relativeCopy();
        record.addProperty("endedAt", Instant.now().toString());
        record.addProperty("result", result);
        record.addProperty("reason", safe.text(reason, "unknown"));
        long from = record.get("from").getAsLong();
        List<HunterLogBuffer.Entry> entries;
        long to;
        synchronized (HunterLogBuffer.get()) {
            entries = HunterLogBuffer.get().tail(5000, "", from);
            to = HunterLogBuffer.get().next();
        }
        JsonArray lines = new JsonArray();
        for (HunterLogBuffer.Entry entry : entries) {
            JsonObject line = new JsonObject();
            line.addProperty("number", entry.number());
            line.addProperty("time", entry.time());
            line.addProperty("dimension", entry.dimension());
            line.addProperty("text", safe.text(entry.text(), entry.dimension()));
            lines.add(line);
        }
        boolean truncated = !entries.isEmpty() && entries.getFirst().number() > from + 1;
        record.add("lines", lines);
        record.addProperty("to", to);
        record.addProperty("truncated", truncated);
        record.add("checks", McpChecks.evaluate(checks, lines, truncated));
        finished = record;
        return record.deepCopy();
    }

    public synchronized void settingChanged(String name, com.google.gson.JsonElement before, com.google.gson.JsonElement after) {
        if (active == null || finished != null) return;
        JsonObject change = new JsonObject(); change.addProperty("name", name); change.add("old", before.deepCopy()); change.add("new", after.deepCopy());
        active.getAsJsonArray("settingsChanged").add(change);
    }

    public void save(JsonObject record) throws Exception {
        Files.createDirectories(directory);
        Path target = directory.resolve(record.get("id").getAsString() + ".json");
        Path temporary = Files.createTempFile(directory, "test-", ".tmp");
        Files.writeString(temporary, record.toString(), StandardCharsets.UTF_8);
        Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        synchronized (this) {
            if (active != null && active.get("id").equals(record.get("id"))) { active = null; finished = null; }
        }
    }

    public JsonArray list() throws Exception {
        JsonArray result = new JsonArray();
        if (!Files.isDirectory(directory)) return result;
        try (var paths = Files.list(directory)) {
            for (Path path : paths.filter(file -> file.getFileName().toString().endsWith(".json")).sorted(Comparator.comparingLong((Path file) -> file.toFile().
                lastModified()).reversed()).limit(20).toList()) {
                JsonObject record = com.google.gson.JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                record.remove("lines");
                result.add(record);
            }
        }
        return result;
    }

    private static void shortText(String value, int maximum, String name) {
        if (value == null || value.isBlank() || value.length() > maximum || value.chars().anyMatch(Character::isISOControl)) throw new IllegalArgumentException("invalid " + name);
    }
}

