package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterPortalMaterials {
    private HunterPortalMaterials() {}

    public static String refusal(HunterRoute route) {
        if (route.player().obsidian() < 14 + route.settings().integer("portal-obsidian-reserve")) return "fourteen obsidian plus reserve required";
        return toolsRefusal(route);
    }

    public static String toolsRefusal(HunterRoute route) {
        if (route.player().usableFlintAndSteel() == 0) return "usable flint and steel required";
        if (route.player().obsidianPickaxes() == 0) return "obsidian-harvesting pickaxe with ten-block durability required";
        return null;
    }
}
