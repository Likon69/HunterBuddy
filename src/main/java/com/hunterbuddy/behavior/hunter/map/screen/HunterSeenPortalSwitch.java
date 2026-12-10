package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.modules.TreeJava;
import meteordevelopment.meteorclient.systems.modules.Modules;

public final class HunterSeenPortalSwitch {
    private HunterSeenPortalSwitch() {}

    private static TreeJava module() { return Modules.get().get(TreeJava.class); }

    public static boolean checked() {
        TreeJava module = module();
        return module == null || module.seenPortalsChecked();
    }

    public static String label() { return "Seen portals: " + (checked() ? "checked" : "ignored"); }

    public static void toggle() {
        TreeJava module = module();
        if (module != null) module.switchSeenPortals();
    }
}
