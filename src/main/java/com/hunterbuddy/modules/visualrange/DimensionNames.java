package com.hunterbuddy.modules.visualrange;

import meteordevelopment.meteorclient.MeteorClient;
import net.minecraft.world.level.Level;

public final class DimensionNames {
    private static final String UNKNOWN = "Unknown";

    private DimensionNames() {
    }

    public static String current() {
        Level world = MeteorClient.mc.level;
        if (world == null) return UNKNOWN;
        String path = world.dimension().identifier().getPath();
        return switch (path) {
            case "overworld" -> "Overworld";
            case "the_nether" -> "Nether";
            case "the_end" -> "The End";
            default -> path;
        };
    }
}
