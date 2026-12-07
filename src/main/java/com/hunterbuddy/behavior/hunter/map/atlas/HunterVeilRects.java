package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

final class HunterVeilRects {
    private static final long LOW_BITS = 0xffffffffL;

    private record Run(int x, int width) {}

    private HunterVeilRects() {}

    static List<HunterAtlasTerrainTile.Rect> of(Set<Long> cells, HunterAtlasData.Bounds bounds) {
        long[] visible = new long[cells.size()];
        int count = 0;
        for (long cell : cells) {
            int x = HunterCell.x(cell), z = HunterCell.z(cell);
            if (x + 1 >= bounds.minX() && x <= bounds.maxX() && z + 1 >= bounds.minZ() && z <= bounds.maxZ()) visible[count++] = rowMajor(x, z);
        }
        Arrays.sort(visible, 0, count);
        return stacked(rows(visible, count));
    }

    private static long rowMajor(int x, int z) { return (long) z << Integer.SIZE | (x - Integer.MIN_VALUE) & LOW_BITS; }

    private static int rowOf(long key) { return (int) (key >> Integer.SIZE); }

    private static int columnOf(long key) { return (int) (key & LOW_BITS) + Integer.MIN_VALUE; }

    private static TreeMap<Integer, List<Run>> rows(long[] sorted, int count) {
        TreeMap<Integer, List<Run>> rows = new TreeMap<>();
        int index = 0;
        while (index < count) {
            int z = rowOf(sorted[index]), start = columnOf(sorted[index]), end = start;
            index++;
            while (index < count && rowOf(sorted[index]) == z && columnOf(sorted[index]) == end + 1) {
                end++;
                index++;
            }
            rows.computeIfAbsent(z, key -> new ArrayList<>()).add(new Run(start, end - start + 1));
        }
        return rows;
    }

    private static List<HunterAtlasTerrainTile.Rect> stacked(TreeMap<Integer, List<Run>> rows) {
        List<HunterAtlasTerrainTile.Rect> rects = new ArrayList<>();
        Map<Run, Integer> open = new HashMap<>();
        int previous = Integer.MIN_VALUE;
        for (Map.Entry<Integer, List<Run>> row : rows.entrySet()) {
            int z = row.getKey();
            Map<Run, Integer> next = new HashMap<>();
            for (Run run : row.getValue()) next.put(run, z - 1 == previous && open.containsKey(run) ? open.remove(run) : z);
            for (Map.Entry<Run, Integer> ended : open.entrySet()) rects.add(rect(ended.getKey(), ended.getValue(), previous));
            open = next;
            previous = z;
        }
        for (Map.Entry<Run, Integer> ended : open.entrySet()) rects.add(rect(ended.getKey(), ended.getValue(), previous));
        return rects;
    }

    private static HunterAtlasTerrainTile.Rect rect(Run run, int firstRow, int lastRow) {
        return new HunterAtlasTerrainTile.Rect(run.x(), firstRow, run.width(), lastRow - firstRow + 1, 0, HunterAtlasCellKind.DECORATION);
    }
}
