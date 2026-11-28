package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.modules.TreeJava;
import meteordevelopment.meteorclient.systems.modules.Modules;

public enum HunterBotStatus {
    OFF, RUNNING, PAUSED, LANDING;

    public static HunterBotStatus current() {
        TreeJava module = Modules.get().get(TreeJava.class);
        return of(HunterBotPause.available(), HunterBotPause.paused(), module != null && module.landingToStop() || HunterActivity.current().detail().landing());
    }

    static HunterBotStatus of(boolean on, boolean paused, boolean landing) {
        if (!on) return OFF;
        if (landing) return LANDING;
        return paused ? PAUSED : RUNNING;
    }
}
