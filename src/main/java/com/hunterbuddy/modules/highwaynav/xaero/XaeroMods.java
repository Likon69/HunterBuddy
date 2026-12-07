package com.hunterbuddy.modules.highwaynav.xaero;

import net.fabricmc.loader.api.FabricLoader;

public final class XaeroMods {
    private XaeroMods() {}

    public static boolean minimapLoaded() {
        return FabricLoader.getInstance().isModLoaded("xaerominimap");
    }

    public static boolean worldMapLoaded() {
        return FabricLoader.getInstance().isModLoaded("xaeroworldmap");
    }

    public static boolean xaeroPlusLoaded() {
        return FabricLoader.getInstance().isModLoaded("xaeroplus");
    }
}
