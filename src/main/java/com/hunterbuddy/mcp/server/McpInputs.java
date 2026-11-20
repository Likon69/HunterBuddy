package com.hunterbuddy.mcp.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public final class McpInputs {
    private McpInputs() {}
    public static JsonObject schema(String properties) {
        return JsonParser.parseString("{\"type\":\"object\",\"properties\":" + properties + ",\"additionalProperties\":false}").getAsJsonObject();
    }
    public static void only(JsonObject args, String... names) {
        for (String name : args.keySet()) if (!java.util.List.of(names).contains(name)) throw new IllegalArgumentException("unknown argument: " + name);
    }

    public static String text(JsonObject args, String key, String fallback) {
        if (!args.has(key)) {
            if (fallback == null) throw new IllegalArgumentException("missing " + key);
            return fallback;
        }
        if (!args.get(key).isJsonPrimitive() || !args.getAsJsonPrimitive(key).isString()) throw new IllegalArgumentException("invalid " + key);
        return args.get(key).getAsString();
    }

    public static long signed(JsonObject args, String key) { return integer(args, key, 0, Integer.MIN_VALUE, Integer.MAX_VALUE); }
    public static double number(JsonObject args, String key, double fallback) {
        if (!args.has(key)) return fallback;
        if (!args.get(key).isJsonPrimitive() || !args.getAsJsonPrimitive(key).isNumber()) throw new IllegalArgumentException("invalid " + key);
        double value = args.get(key).getAsDouble();
        if (!Double.isFinite(value)) throw new IllegalArgumentException("invalid " + key);
        return value;
    }
    public static boolean flag(JsonObject args, String key) {
        if (!args.has(key)) return false;
        if (!args.get(key).isJsonPrimitive() || !args.getAsJsonPrimitive(key).isBoolean()) throw new IllegalArgumentException("invalid " + key);
        return args.get(key).getAsBoolean();
    }
    public static long integer(JsonObject args, String key, long fallback, long maximum) {
        return integer(args, key, fallback, 0, maximum);
    }

    public static long integer(JsonObject args, String key, long fallback, long minimum, long maximum) {
        if (!args.has(key)) return fallback;
        try {
            if (!args.get(key).isJsonPrimitive() || !args.getAsJsonPrimitive(key).isNumber()) throw new IllegalArgumentException();
            long value = args.get(key).getAsBigDecimal().longValueExact();
            if (value < minimum || value > maximum) throw new IllegalArgumentException();
            return value;
        } catch (RuntimeException error) { throw new IllegalArgumentException("invalid " + key); }
    }
}
