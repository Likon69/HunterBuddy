package com.hunterbuddy.mcp.server;

import java.util.Set;

public final class McpPermissions {
    public static final Set<String> BARITONE = Set.of("allowSprint", "allowParkour", "allowJumpAt256", "allowDiagonalAscend", "allowDiagonalDescend",
        "freeLook", "primaryTimeoutMS", "failureTimeoutMS", "planAheadPrimaryTimeoutMS", "elytraAutoJump", "elytraFireworkSpeed",
        "elytraFireworkSetbackUseDelay", "elytraMinimumAvoidance", "elytraConserveFireworks", "elytraTermsAccepted");
    public static final Set<String> BLOCKS = Set.of("obsidian", "nether_portal", "chest", "ender_chest", "shulker_box", "lava", "water", "spawner", "bed", "sign");
    private McpPermissions() {}
    public static void baritone(String name) { if (!BARITONE.contains(name)) throw new IllegalArgumentException("Baritone setting not allowed"); }
    public static void block(String name) { if (!BLOCKS.contains(name)) throw new IllegalArgumentException("block not allowed"); }
    public static void hunter(String name) {
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        boolean forbiddenHunterSetting = (!name.startsWith("hunter-") && !name.equals("exits-at-once") && !name.equals("crossing-measure-log")
            || lower.matches(".*(coord|position|location|corner|waypoint|reset|open-map|map-screen|regear-cell|regear-pos).*" )
            || lower.matches(".*[-_](x|y|z)([-_].*|$)"));
        if (forbiddenHunterSetting) throw new IllegalArgumentException("Hunter setting not allowed");
    }
    public static void confirm(boolean required, boolean confirmed) { if (required && !confirmed) throw new IllegalArgumentException("confirmation required"); }
}
