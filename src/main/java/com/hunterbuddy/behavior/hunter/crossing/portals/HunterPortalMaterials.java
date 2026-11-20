package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;

public final class HunterPortalMaterials {
    private HunterPortalMaterials() {}

    public static String refusal(HunterPlayerView player, HunterSettings settings) {
        if (player.obsidian() < 14 + settings.integer("portal-obsidian-reserve")) return "fourteen obsidian plus reserve required";
        return toolsRefusal(player);
    }

    public static String toolsRefusal(HunterPlayerView player) {
        if (player.usableFlintAndSteel() == 0) return "usable flint and steel required";
        if (player.obsidianPickaxes() == 0) return "obsidian-harvesting pickaxe with ten-block durability required";
        return null;
    }
}
