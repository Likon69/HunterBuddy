package com.hunterbuddy.behavior.hunter.map.atlas;

import java.util.ArrayList;
import java.util.List;

final class HunterTerrainTileGrid {
    static final int TEXELS = 256;
    private static final int MIN_LEVEL = -(int) Math.ceil(Math.log(2.0 * HunterWorldLimit.CHUNKS / TEXELS) / Math.log(2));
    private static final int MAX_LEVEL = 6;

    record Key(int level, int x, int z) {
        Key parent() { return new Key(level - 1, Math.floorDiv(x, 2), Math.floorDiv(z, 2)); }

        List<Key> children() {
            return List.of(new Key(level + 1, x * 2, z * 2), new Key(level + 1, x * 2 + 1, z * 2), new Key(level + 1, x * 2, z * 2 + 1), new Key(level + 1, x * 2 + 1, z * 2 + 1));
        }
    }

    private HunterTerrainTileGrid() {}

    static double texelScale(int level) { return Math.pow(2, level); }

    static double extent(int level) { return TEXELS / texelScale(level); }

    static double originX(Key key) { return key.x() * extent(key.level()); }

    static double originZ(Key key) { return key.z() * extent(key.level()); }

    static int levelFor(double wantedTexelScale) {
        int level = (int) Math.round(Math.log(Math.max(wantedTexelScale, Double.MIN_VALUE)) / Math.log(2));
        return Math.max(MIN_LEVEL, Math.min(MAX_LEVEL, level));
    }

    static List<Key> visible(double centerX, double centerZ, double reachX, double reachZ, int level) {
        double extent = extent(level);
        int first = (int) Math.floor(-HunterWorldLimit.CHUNKS / extent), last = (int) Math.floor(HunterWorldLimit.CHUNKS / extent);
        int fromX = Math.max(first, (int) Math.floor((centerX - reachX) / extent)), toX = Math.min(last, (int) Math.floor((centerX + reachX) / extent));
        int fromZ = Math.max(first, (int) Math.floor((centerZ - reachZ) / extent)), toZ = Math.min(last, (int) Math.floor((centerZ + reachZ) / extent));
        List<Key> keys = new ArrayList<>();
        for (int x = fromX; x <= toX; x++) for (int z = fromZ; z <= toZ; z++) keys.add(new Key(level, x, z));
        return keys;
    }
}
