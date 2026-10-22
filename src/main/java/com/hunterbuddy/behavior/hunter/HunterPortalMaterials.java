package com.hunterbuddy.behavior.hunter;

public final class HunterPortalMaterials {
    private HunterPortalMaterials() {}

    static String refusal(HunterRoute route) {
        if (route.player.obsidian() < 14 + route.settings.integer("portal-obsidian-reserve")) return "fourteen obsidian plus reserve required";
        return toolsRefusal(route);
    }

    static String toolsRefusal(HunterRoute route) {
        if (route.player.usableFlintAndSteel() == 0) return "usable flint and steel required";
        if (route.player.obsidianPickaxes() == 0) return "obsidian-harvesting pickaxe with ten-block durability required";
        return null;
    }
}
