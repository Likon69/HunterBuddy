package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.modules.TreeJava;
import meteordevelopment.meteorclient.systems.modules.Modules;

public final class HunterLavaFlowSwitch {
    private HunterLavaFlowSwitch() {}

    private static TreeJava module() { return Modules.get().get(TreeJava.class); }

    public static boolean counted() {
        TreeJava module = module();
        return module == null || module.lavaFlowCounted();
    }

    public static String label() { return "Lava flow: " + (counted() ? "counted" : "ignored"); }

    public static void toggle() {
        TreeJava module = module();
        if (module != null) module.switchLavaFlow();
    }
}
