package com.hunterbuddy.mcp.tests;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.regex.Pattern;

public final class McpChecks {
    private static final int MAX_CHECKS = 32;
    private static final int MAX_TEXT = 256;
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9 _.:-]{1,64}");

    private McpChecks() {}

    public static JsonArray requested(JsonObject args) {
        JsonArray checks = new JsonArray();
        if (!args.has("checks")) return checks;
        if (!args.get("checks").isJsonArray() || args.getAsJsonArray("checks").size() > MAX_CHECKS) throw new IllegalArgumentException("checks must be an array of at most " + MAX_CHECKS);
        for (JsonElement element : args.getAsJsonArray("checks")) {
            if (!element.isJsonObject()) throw new IllegalArgumentException("each check must be an object");
            JsonObject check = element.getAsJsonObject();
            for (String key : check.keySet()) if (!java.util.Set.of("name", "contains", "absent", "requires").contains(key)) throw new IllegalArgumentException("unknown check field: " + key);
            if (!NAME.matcher(text(check, "name")).matches()) throw new IllegalArgumentException("invalid check name");
            text(check, "contains");
            if (check.has("requires")) text(check, "requires");
            if (check.has("absent") && !(check.get("absent").isJsonPrimitive() && check.getAsJsonPrimitive("absent").isBoolean())) throw new IllegalArgumentException("absent must be a boolean");
            checks.add(check);
        }
        return checks;
    }

    public static JsonArray evaluate(JsonArray checks, JsonArray lines, boolean truncated) {
        JsonArray results = new JsonArray();
        if (checks == null) return results;
        for (JsonElement element : checks) {
            JsonObject check = element.getAsJsonObject();
            boolean absent = check.has("absent") && check.get("absent").getAsBoolean();
            String requires = check.has("requires") ? check.get("requires").getAsString() : null;
            JsonObject result = new JsonObject();
            result.addProperty("name", check.get("name").getAsString());
            long found = find(lines, check.get("contains").getAsString());
            if (requires != null && find(lines, requires) < 0) outcome(result, "not_tested", -1, "required situation not seen");
            else if (found >= 0) outcome(result, absent ? "failed" : "passed", found, absent ? "forbidden line present" : "line present");
            else if (truncated) outcome(result, "not_tested", -1, "log truncated: absence cannot be concluded");
            else outcome(result, absent ? "passed" : "failed", -1, absent ? "line absent" : "line absent from the record");
            results.add(result);
        }
        return results;
    }

    private static String text(JsonObject check, String key) {
        if (!check.has(key) || !check.get(key).isJsonPrimitive() || !check.getAsJsonPrimitive(key).isString()) throw new IllegalArgumentException(key + " must be a string");
        String value = check.get(key).getAsString();
        if (value.isBlank() || value.length() > MAX_TEXT) throw new IllegalArgumentException(key + " must be 1 to " + MAX_TEXT + " characters");
        return value;
    }

    private static long find(JsonArray lines, String contains) {
        for (JsonElement line : lines) {
            JsonObject entry = line.getAsJsonObject();
            if (entry.get("text").getAsString().contains(contains)) return entry.get("number").getAsLong();
        }
        return -1;
    }

    private static void outcome(JsonObject result, String status, long evidence, String note) {
        result.addProperty("status", status);
        if (evidence >= 0) result.addProperty("evidence", evidence);
        result.addProperty("note", note);
    }
}
