package com.hunterbuddy.mcp.actions;

import java.util.Set;
import com.hunterbuddy.mcp.server.McpPermissions;

public final class McpItemEffects {
    private static final Set<String> CONSUMED = Set.of("firework_rocket", "ender_pearl", "ender_eye", "snowball", "egg", "experience_bottle", "splash_potion",
        "lingering_potion", "bone_meal", "bow", "crossbow", "trident");
    private static final Set<String> PLACED = Set.of("bucket", "flint_and_steel", "fire_charge", "armor_stand", "end_crystal", "painting", "item_frame", "glow_item_frame");
    private McpItemEffects() {}
    public static String expected(String id, boolean block, boolean consumable) {
        String name = id.startsWith("minecraft:") ? id.substring(10) : id;
        if (block || PLACED.contains(name) || name.endsWith("_bucket") || name.endsWith("_boat") || name.endsWith("_raft") || name.endsWith("minecart")) return "place";
        if (consumable || CONSUMED.contains(name) || name.endsWith("_spawn_egg")) return "consume";
        return "";
    }
    public static void require(String expected, boolean confirm, String supplied) {
        if (expected.isEmpty()) return;
        McpPermissions.confirm(true, confirm);
        if (!expected.equals(supplied)) throw new IllegalArgumentException("expected item effect required: " + expected);
    }
}
