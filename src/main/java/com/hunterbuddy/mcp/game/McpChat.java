package com.hunterbuddy.mcp.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import meteordevelopment.meteorclient.events.game.ReceiveMessageEvent;
import meteordevelopment.orbit.EventHandler;
import com.hunterbuddy.mcp.server.McpInputs;

public final class McpChat {
    private record Message(long number, String text, String dimension) {}
    private final ArrayDeque<Message> messages = new ArrayDeque<>();
    private final McpCoords coords;
    private long next;
    public McpChat(McpCoords coords) { this.coords = coords; }
    @EventHandler
    private synchronized void received(ReceiveMessageEvent event) {
        var world = net.minecraft.client.MinecraftClient.getInstance().world;
        accept(event.getMessage().getString(), world == null ? "unknown" : world.getRegistryKey().getValue().toString());
    }
    public synchronized void accept(String message, String dimension) {
        messages.addLast(new Message(++next, message, dimension));
        while (messages.size() > 200) messages.removeFirst();
    }
    public synchronized JsonObject read(JsonObject args) {
        McpInputs.only(args, "since");
        long since = McpInputs.integer(args, "since", 0, Long.MAX_VALUE);
        JsonArray lines = new JsonArray();
        for (Message message : messages) if (message.number() > since) {
            JsonObject line = new JsonObject(); line.addProperty("number", message.number()); line.addProperty("text", coords.text(message.text(),
                message.dimension())); lines.add(line);
        }
        JsonObject result = new JsonObject(); result.add("messages", lines); result.addProperty("next", next); return result;
    }
    public synchronized void clear() { messages.clear(); }
}
