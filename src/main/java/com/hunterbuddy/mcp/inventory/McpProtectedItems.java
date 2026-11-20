package com.hunterbuddy.mcp.inventory;

public final class McpProtectedItems {
    private McpProtectedItems() {}
    public static boolean protectedItem(String id, boolean enchanted) {
        return enchanted || id.equals("minecraft:elytra") || id.equals("minecraft:totem_of_undying") || id.equals("minecraft:ender_chest")
            || id.equals("minecraft:shulker_box") || id.startsWith("minecraft:") && id.endsWith("_shulker_box");
    }
}
