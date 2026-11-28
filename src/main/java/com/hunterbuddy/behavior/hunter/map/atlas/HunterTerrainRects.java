package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class HunterTerrainRects {
    record Region(int minX, int minZ, int maxX, int maxZ) {
        boolean contains(long tile) {
            int x = HunterCell.x(tile), z = HunterCell.z(tile);
            return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
        }
    }

    private static final int COARSE_FROM = 5;
    private static final int REGION_CHUNKS = 32;

    private HunterTerrainRects() {}

    static int sceneLevel(int tileLevel) { return Math.max(0, -tileLevel); }

    static Region regionOf(HunterTerrainTileGrid.Key key) {
        double extent = HunterTerrainTileGrid.extent(key.level());
        int minX = (int) Math.floor(HunterTerrainTileGrid.originX(key)), minZ = (int) Math.floor(HunterTerrainTileGrid.originZ(key));
        return new Region(Math.floorDiv(minX, REGION_CHUNKS), Math.floorDiv(minZ, REGION_CHUNKS),
            Math.floorDiv(minX + (int) Math.ceil(extent) - 1, REGION_CHUNKS), Math.floorDiv(minZ + (int) Math.ceil(extent) - 1, REGION_CHUNKS));
    }

    static long signature(Map<Long, HunterAtlasTerrainTile> tiles, Region region) {
        long sum = 0;
        for (Map.Entry<Long, HunterAtlasTerrainTile> entry : tiles.entrySet()) {
            if (region.contains(entry.getKey())) sum += 31L * entry.getKey() + System.identityHashCode(entry.getValue()) + 1;
        }
        return sum;
    }

    static List<HunterAtlasTerrainTile.Rect> of(Map<Long, HunterAtlasTerrainTile> tiles, Region region, int level) {
        List<HunterAtlasTerrainTile.Rect> rectangles = new ArrayList<>();
        Map<Long, long[]> coarse = new HashMap<>();
        int step = 1 << level;
        for (HunterAtlasTerrainTile tile : tiles.values()) {
            if (!region.contains(tile.key())) continue;
            int x = HunterCell.x(tile.key()), z = HunterCell.z(tile.key());
            if (level < COARSE_FROM) rectangles.addAll(tile.level(level));
            else {
                long bucket = HunterCell.key(Math.floorDiv(x * REGION_CHUNKS, step), Math.floorDiv(z * REGION_CHUNKS, step));
                long[] counts = coarse.computeIfAbsent(bucket, ignored -> new long[HunterAtlasTerrainTile.PALETTE]);
                int[] add = tile.counts();
                for (int state = 0; state < counts.length; state++) counts[state] += add[state];
            }
        }
        coarse.forEach((bucket, counts) -> rectangles.add(new HunterAtlasTerrainTile.Rect(
            HunterCell.x(bucket) * (double) step, HunterCell.z(bucket) * (double) step,
            step, step, HunterAtlasTerrainTile.color(counts, (long) step * step, HunterAtlasTerrainTile.VIVID),
            HunterAtlasTerrainTile.color(counts, (long) step * step, HunterAtlasTerrainTile.BAND), HunterAtlasCellKind.of(counts))));
        return rectangles;
    }
}
