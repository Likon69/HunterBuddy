package com.hunterbuddy.behavior.hunter.spatial;

import com.hunterbuddy.behavior.mc.world.WorldReader;

public enum HunterDimension {
    OVERWORLD("minecraft:overworld"), NETHER("minecraft:the_nether");

    private static final int ROOF_Y = 127;
    private final String key;

    HunterDimension(String key) {
        this.key = key;
    }

    public String key() { return key; }

    public boolean openSky(int y) { return this == OVERWORLD || y > ROOF_Y; }

    public HunterDimension opposite() {
        return this == OVERWORLD ? NETHER : OVERWORLD;
    }

    public double project(double coordinate) {
        return this == NETHER ? coordinate * 8 : coordinate / 8;
    }

    public static boolean hasCeiling(WorldReader world) {
        return world.client().level.dimensionType().hasCeiling();
    }

    public static HunterDimension from(String key) {
        for (HunterDimension dimension : values()) if (dimension.key.equals(key)) return dimension;
        return null;
    }
}
