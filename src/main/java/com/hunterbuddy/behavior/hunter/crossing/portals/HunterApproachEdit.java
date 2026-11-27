package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;

final class HunterApproachEdit {
    private static final int PORTAL_FRAME_BLOCKS = 14;

    private HunterApproachEdit() {}

    static boolean places(HunterCheckContext check, HunterPortalApproach approach) {
        return approach.dryFloorProven()
            && check.route().player().obsidian() > PORTAL_FRAME_BLOCKS + check.route().settings().integer("portal-obsidian-reserve");
    }

    static String label(HunterCheckContext check, HunterPortalApproach approach) { return places(check, approach) ? "break+place" : "break"; }
}
