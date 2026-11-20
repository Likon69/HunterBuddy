package com.hunterbuddy.mcp.server;

import com.google.gson.JsonObject;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import com.hunterbuddy.mcp.game.McpCoords;

public final class McpActionLog {
    private final McpCoords coords;
    private final Supplier<String> dimension;
    private final UnaryOperator<String> filter;
    private final Consumer<String> sink;
    public McpActionLog(McpCoords coords, Supplier<String> dimension, UnaryOperator<String> filter, Consumer<String> sink) {
        this.coords = coords; this.dimension = dimension; this.filter = filter; this.sink = sink;
    }
    public void write(String tool, JsonObject args, String response, Throwable failure) {
        if (McpAnnotations.effects(tool).equals("none")) return;
        if (tool.equals("baritone") && args.has("action") && args.get("action").isJsonPrimitive()
            && java.util.Set.of("status", "settings_get").contains(args.get("action").getAsString())) return;
        String world = dimension.get();
        String reason = failure == null ? "ok" : "refused:" + coords.relativeCopy().text(String.valueOf(root(failure).getMessage()), world);
        if (failure == null && response != null) {
            var parsed = com.google.gson.JsonParser.parseString(response);
            boolean unconfirmedAction = (parsed.isJsonObject() && parsed.getAsJsonObject().has("state")
                && parsed.getAsJsonObject().get("state").getAsString().equals("unconfirmed"));
            if (unconfirmedAction) reason = "refused:unconfirmed";
            boolean refusedOrder = (parsed.isJsonObject() && parsed.getAsJsonObject().has("order") && !parsed.getAsJsonObject().get("order").isJsonNull()
                && parsed.getAsJsonObject().get("order").getAsString().contains("refused"));
            if (refusedOrder) reason = "refused:" + coords.relativeCopy().text(parsed.getAsJsonObject().get("order").getAsString(), world);
        }
        JsonObject parameters = args.deepCopy();
        if (coords.raw() && tool.equals("map_order") && args.has("x") && args.has("z")) {
            JsonObject point = coords.relativeCopy().chunk(McpInputs.text(args, "dimension", world), args.get("x").getAsDouble(), args.get("z").getAsDouble());
            parameters.add("x", point.get("x")); parameters.add("z", point.get("z"));
        }
        sink.accept(filter.apply("MCP_ACTION tool=" + tool + " paramsRelative=" + parameters + " result=" + reason.replaceAll("[\\r\\n]+", " ")));
    }
    private static Throwable root(Throwable failure) { while (failure.getCause() != null) failure = failure.getCause(); return failure; }
}
