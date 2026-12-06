package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;

public final class HunterPortalMaterials {
    private static final int PORTAL_OBSIDIAN = 14;

    private HunterPortalMaterials() {}

    public static String refusal(HunterPlayerView player, HunterSettings settings) {
        String obsidian = obsidianRefusal(player, settings);
        return obsidian != null ? obsidian : toolsRefusal(player);
    }

    public static String skipRefusal(HunterPlayerView player, HunterSettings settings) {
        String tools = toolsRefusal(player);
        return tools != null ? tools : refusal(player, settings);
    }

    public static String obsidianRefusal(HunterPlayerView player, HunterSettings settings) {
        return obsidianShort(player.obsidian(), PORTAL_OBSIDIAN + settings.integer("portal-obsidian-reserve")) ? "fourteen obsidian plus reserve required" : null;
    }

    public static String returnRefusal(HunterPlayerView player, HunterSettings settings) {
        if (obsidianShort(player.obsidian(), PORTAL_OBSIDIAN)) return "fourteen obsidian required for the return";
        return toolsRefusal(player);
    }

    static boolean obsidianShort(int obsidian, int required) { return obsidian < required; }

    public static String toolsRefusal(HunterPlayerView player) {
        if (player.usableFlintAndSteel() == 0) return "usable flint and steel required";
        if (player.obsidianPickaxes() == 0) return "obsidian-harvesting pickaxe with ten-block durability required";
        return null;
    }
}
