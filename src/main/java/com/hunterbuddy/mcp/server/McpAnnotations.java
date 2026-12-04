package com.hunterbuddy.mcp.server;

import com.google.gson.JsonObject;
import java.util.Set;

public final class McpAnnotations {
    private static final Set<String> READ = Set.of("boot_status", "hunter_status", "player_state", "log_tail", "map_data", "map_overview", "wait_result", "test_list",
        "inventory", "screen_state", "world_block", "world_scan", "nearby_entities", "chat_read", "hunter_settings_get");
    private McpAnnotations() {}
    public static JsonObject of(String name) {
        boolean read = READ.contains(name);
        JsonObject result = new JsonObject();
        result.addProperty("readOnlyHint", read);
        result.addProperty("destructiveHint", Set.of("use", "attack", "slot_click", "baritone", "hunter_toggle", "hunter_resume", "control_release",
            "map_order", "hunter_settings_set", "server_disconnect").contains(name));
        result.addProperty("idempotentHint", read || Set.of("look", "hotbar", "control_release", "hunter_toggle", "hunter_pause", "hunter_resume").contains(name));
        result.addProperty("openWorldHint", !Set.of("boot_status", "test_list", "wait_start", "wait_result", "wait_cancel").contains(name));
        return result;
    }
    public static String effects(String name) {
        if (READ.contains(name) || name.startsWith("wait_") || name.startsWith("test_") || name.equals("map_select") || name.equals("map_xaero")) return "none";
        return switch (name) {
            case "use" -> "consumption, placement, inventory";
            case "attack" -> "breaking, combat";
            case "baritone", "map_order", "hunter_toggle", "hunter_resume", "control_release" -> "movement, consumption, placement, breaking, inventory";
            case "slot_click", "container_open", "screen_close", "swap_offhand", "hotbar" -> "inventory";
            case "hunter_settings_set" -> "settings";
            case "server_connect", "server_disconnect" -> "connection";
            default -> "movement";
        };
    }
}
