package com.hunterbuddy.behavior.hunter;

public enum HunterDimension {
    OVERWORLD("minecraft:overworld"), NETHER("minecraft:the_nether");

    private final String key;

    HunterDimension(String key) {
        this.key = key;
    }

    public HunterDimension opposite() {
        return this == OVERWORLD ? NETHER : OVERWORLD;
    }

    public double project(double coordinate) {
        return this == NETHER ? coordinate * 8 : coordinate / 8;
    }

    public static HunterDimension from(String key) {
        for (HunterDimension dimension : values()) if (dimension.key.equals(key)) return dimension;
        return null;
    }
}
