package com.hunterbuddy.modules.messenger.ui;

import com.mojang.blaze3d.platform.Window;
import meteordevelopment.meteorclient.MeteorClient;

public final class Pointer {
    private Pointer() {
    }

    public static double x() {
        Window window = MeteorClient.mc.getWindow();
        return MeteorClient.mc.mouseHandler.getScaledXPos(window) * window.getGuiScale();
    }

    public static double y() {
        Window window = MeteorClient.mc.getWindow();
        return MeteorClient.mc.mouseHandler.getScaledYPos(window) * window.getGuiScale();
    }

    public static double fromGui(double value) {
        return value * MeteorClient.mc.getWindow().getGuiScale();
    }
}
