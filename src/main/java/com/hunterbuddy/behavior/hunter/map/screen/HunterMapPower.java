package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonStyle;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.modules.TreeJava;
import meteordevelopment.meteorclient.systems.modules.Modules;

final class HunterMapPower {
    private HunterMapPower() {}

    private static TreeJava module() { return Modules.get().get(TreeJava.class); }

    static boolean on() {
        TreeJava module = module();
        return module != null && module.isActive();
    }

    static String label() { return label(on()); }

    static String label(boolean on) { return on ? "Stop" : "Start"; }

    static HunterMapButtonStyle style() { return style(on()); }

    static HunterMapButtonStyle style(boolean on) { return on ? HunterMapButtonStyle.DESTRUCTIVE : HunterMapButtonStyle.PRIMARY; }

    static void toggle(String server) {
        TreeJava module = module();
        if (module == null) return;
        if (on()) HunterMapOrders.stopFromMap(server);
        module.toggle();
    }
}
