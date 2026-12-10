package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailKind;
import com.hunterbuddy.modules.TreeJava;
import meteordevelopment.meteorclient.systems.modules.Modules;

public final class HunterTrailKindSwitch {
    private HunterTrailKindSwitch() {}

    private static TreeJava module() { return Modules.get().get(TreeJava.class); }

    public static HunterTrailKind kind() {
        TreeJava module = module();
        return module == null ? HunterTrailKind.BOTH : module.trailKind();
    }

    public static String label() {
        return "Trails: " + switch (kind()) {
            case BOTH -> "both";
            case OLD_ONLY -> "1.12";
            case MODERN_ONLY -> "modern";
        };
    }

    public static void toggle() {
        TreeJava module = module();
        if (module != null) module.switchTrailKind();
    }
}
