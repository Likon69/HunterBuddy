package com.hunterbuddy.mcp.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.hunterbuddy.mcp.server.McpLogFormats;

public final class McpCoords {
    private record Origin(double x, double y, double z, long chunkX, long chunkZ) {}
    private static final Pattern NUMBERS = Pattern.compile("-?\\d+(?:\\.\\d+)?");
    private static final Pattern DIMENSION = Pattern.compile("\\bdim=([a-zA-Z_:]+)");
    private final Map<String, Origin> origins = new ConcurrentHashMap<>();
    private volatile boolean raw;

    public void raw(boolean value) { raw = value; }
    public boolean raw() { return raw; }
    public void clear() { origins.clear(); }
    public McpCoords relativeCopy() { McpCoords copy = new McpCoords(); copy.origins.putAll(origins); return copy; }

    public JsonObject chunk(String dimension, double x, double z) {
        Origin origin = origins.get(McpDimension.key(dimension));
        if (!raw && origin == null) throw new IllegalArgumentException("coordinate origin unavailable");
        JsonObject result = new JsonObject();
        result.addProperty("x", raw ? x : x - origin.chunkX());
        result.addProperty("z", raw ? z : z - origin.chunkZ());
        result.addProperty("unit", "chunk");
        result.addProperty("relative", !raw);
        return result;
    }

    public long absoluteChunk(String dimension, long value, boolean x) {
        Origin origin = origins.get(McpDimension.key(dimension));
        if (!raw && origin == null) throw new IllegalArgumentException("coordinate origin unavailable");
        return Math.addExact(value, raw ? 0 : x ? origin.chunkX() : origin.chunkZ());
    }

    public double absoluteBlock(String dimension, double value, String axis) {
        Origin origin = origins.get(McpDimension.key(dimension));
        if (!Double.isFinite(value) || !raw && origin == null) throw new IllegalArgumentException("coordinate origin unavailable");
        double absolute = raw ? value : value + switch (axis) { case "x" -> origin.x(); case "y" -> origin.y(); case "z" -> origin.z();
            default -> throw new IllegalArgumentException("invalid axis"); };
        if (!Double.isFinite(absolute) || absolute < Integer.MIN_VALUE || absolute > Integer.MAX_VALUE) throw new IllegalArgumentException("position out of range");
        return absolute;
    }

    public void origin(String dimension, double x, double y, double z) {
        String key = McpDimension.key(dimension);
        put(key, x, y, z);
        for (HunterDimension known : HunterDimension.values()) {
            if (known.name().equals(key)) put(known.opposite().name(), known.project(x), y, known.project(z));
        }
    }

    private void put(String key, double x, double y, double z) {
        origins.putIfAbsent(key, new Origin(x, y, z, Math.floorDiv((long) Math.floor(x), 16), Math.floorDiv((long) Math.floor(z), 16)));
    }

    public JsonObject position(String dimension, double x, double y, double z) {
        Origin origin = origins.get(McpDimension.key(dimension));
        if (!raw && origin == null) throw new IllegalArgumentException("coordinate origin unavailable");
        JsonObject result = new JsonObject();
        result.addProperty("x", raw ? x : x - origin.x());
        result.addProperty("y", raw ? y : y - origin.y());
        result.addProperty("z", raw ? z : z - origin.z());
        result.addProperty("relative", !raw);
        return result;
    }

    public String text(String input, String dimension) {
        if (raw || input == null) return input;
        Matcher declared = DIMENSION.matcher(input);
        if (declared.find()) dimension = declared.group(1);
        Origin origin = origins.get(McpDimension.key(dimension));
        List<String> replacements = new ArrayList<>();
        String safe = input;
        for (McpLogFormats.Format format : McpLogFormats.all()) {
            Matcher matcher = format.pattern().matcher(safe);
            while (matcher.find()) {
                Origin selected = origin;
                if (format.layout() == McpLogFormats.Layout.DIMENSION_PREFIX) {
                    String prefix = safe.substring(safe.lastIndexOf(' ', matcher.start("pos")) + 1, matcher.start("pos"));
                    if (prefix.contains("OVERWORLD:")) selected = origins.get(McpDimension.key("OVERWORLD"));
                    else if (prefix.contains("NETHER:")) selected = origins.get(McpDimension.key("NETHER"));
                }
                if (format.layout() == McpLogFormats.Layout.ANALYSIS_WINDOW) selected = origins.get(McpDimension.opposite(dimension));
                String relative = convert(format, matcher.group("pos"), selected);
                String marker = "\uE000" + Character.toString(0xE100 + replacements.size()) + "\uE001";
                replacements.add(relative);
                safe = safe.substring(0, matcher.start("pos")) + marker + safe.substring(matcher.end("pos"));
                matcher = format.pattern().matcher(safe);
            }
        }
        for (int at = 0; at < replacements.size(); at++) {
            safe = safe.replace("\uE000" + Character.toString(0xE100 + at) + "\uE001", replacements.get(at));
        }
        return safe;
    }

    private String convert(McpLogFormats.Format format, String text, Origin origin) {
        McpLogFormats.Unit unit = format.unit();
        if (unit == McpLogFormats.Unit.HIDDEN) return "[hidden]";
        if (unit == McpLogFormats.Unit.RELATIVE_BLOCK) return "[rel block " + text + "]";
        if (unit == McpLogFormats.Unit.RELATIVE_CHUNK) return "[rel chunk " + text + "]";
        if (origin == null) return "[hidden]";
        try {
            List<Double> numbers = new ArrayList<>();
            if (unit == McpLogFormats.Unit.PACKED_CHUNK) {
                long key = Long.parseLong(text);
                numbers.add((double) (int) (key >> 32));
                numbers.add((double) (int) key);
            } else {
                Matcher matcher = NUMBERS.matcher(text);
                while (matcher.find()) numbers.add(Double.parseDouble(matcher.group()));
            }
            boolean chunk = unit == McpLogFormats.Unit.CHUNK || unit == McpLogFormats.Unit.PACKED_CHUNK;
            double x = chunk ? origin.chunkX() : origin.x();
            double z = chunk ? origin.chunkZ() : origin.z();
            List<String> relative = new ArrayList<>();
            for (int at = 0; at < numbers.size(); at++) {
                double offset = numbers.size() == 3 ? (at == 0 ? x : at == 1 ? origin.y() : z)
                    : format.layout() == McpLogFormats.Layout.ANALYSIS_WINDOW ? (at < 2 ? x : z) : (at % 2 == 0 ? x : z);
                double value = numbers.get(at) - offset;
                if (!Double.isFinite(value)) return "[hidden]";
                relative.add(Double.toString(value));
            }
            return "[rel " + (chunk ? "chunk " : "block ") + String.join(",", relative) + "]";
        } catch (RuntimeException error) { return "[hidden]"; }
    }

    public JsonElement sanitize(JsonElement element, String dimension) {
        if (element.isJsonObject()) {
            JsonObject result = new JsonObject();
            element.getAsJsonObject().entrySet().forEach(entry -> result.add(entry.getKey(), sanitize(entry.getValue(), dimension)));
            return result;
        }
        if (element.isJsonArray()) {
            JsonArray result = new JsonArray();
            element.getAsJsonArray().forEach(value -> result.add(sanitize(value, dimension)));
            return result;
        }
        return element.isJsonPrimitive() && element.getAsJsonPrimitive().isString() ? new JsonPrimitive(text(element.getAsString(), dimension)) : element.deepCopy();
    }
}

