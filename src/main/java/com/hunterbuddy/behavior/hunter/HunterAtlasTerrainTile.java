package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class HunterAtlasTerrainTile {
    static final byte UNKNOWN = 0;
    static final byte OUTSIDE = 1;
    static final byte TRAIL = 2;
    static final byte COVERED = 3;
    static final byte FLOWN = 4;
    private static final int[] COLORS = {0, 0xff172333, 0xff60c5ee, 0xff5266b8, 0xff32bc99};
    private final long key;
    private final byte[] cells;
    private final List<List<Rect>> levels;
    private final int[] counts;

    record Rect(double x, double z, double width, double height, int color) {}
    private record Run(int x, int width, int color) {}

    HunterAtlasTerrainTile(long key, byte[] cells) {
        this.key = key;
        this.cells = cells.clone();
        counts = new int[COLORS.length];
        for (byte cell : cells) counts[cell]++;
        List<List<Rect>> built = new ArrayList<>();
        for (int step = 1; step <= HunterRegion.CHUNKS; step *= 2) built.add(build(step));
        levels = List.copyOf(built);
    }

    long key() { return key; }
    byte[] cells() { return cells.clone(); }
    byte cell(int index) { return cells[index]; }
    static String label(byte state) {
        return switch (state) {
            case OUTSIDE -> "Known terrain";
            case TRAIL -> "Trail";
            case COVERED -> "Trail | Received, not flown";
            case FLOWN -> "Trail | Flown";
            default -> "Unknown terrain";
        };
    }
    int[] counts() { return counts.clone(); }
    List<Rect> level(int level) { return levels.get(Math.min(level, levels.size() - 1)); }

    static int color(int[] counts, long area) {
        long[] values = new long[counts.length];
        for (int state = 0; state < counts.length; state++) values[state] = counts[state];
        return color(values, area);
    }

    static int color(long[] counts, long area) {
        long known = 0, red = 0, green = 0, blue = 0;
        for (int state = OUTSIDE; state < COLORS.length; state++) {
            known += counts[state];
            red += (long) (COLORS[state] >> 16 & 255) * counts[state];
            green += (long) (COLORS[state] >> 8 & 255) * counts[state];
            blue += (long) (COLORS[state] & 255) * counts[state];
        }
        if (known == 0) return 0;
        int alpha = (int) Math.max(1, Math.min(255, 255 * known / area));
        return alpha << 24 | (int) (red / known) << 16 | (int) (green / known) << 8 | (int) (blue / known);
    }

    private List<Rect> build(int step) {
        List<Rect> rectangles = new ArrayList<>();
        Map<Run, Rect> previous = new HashMap<>();
        for (int z = 0; z < HunterRegion.CHUNKS; z += step) {
            Map<Run, Rect> row = new HashMap<>();
            int x = 0;
            while (x < HunterRegion.CHUNKS) {
                int color = block(x, z, step);
                int end = x + step;
                while (end < HunterRegion.CHUNKS && block(end, z, step) == color) end += step;
                if (color != 0) {
                    Run run = new Run(x, end - x, color);
                    Rect prior = previous.remove(run);
                    row.put(run, prior == null ? new Rect(HunterCell.x(key) * 32.0 + x, HunterCell.z(key) * 32.0 + z, end - x, step, color)
                        : new Rect(prior.x(), prior.z(), prior.width(), prior.height() + step, color));
                }
                x = end;
            }
            rectangles.addAll(previous.values());
            previous = row;
        }
        rectangles.addAll(previous.values());
        return List.copyOf(rectangles);
    }

    private int block(int x, int z, int step) {
        int[] counts = new int[COLORS.length];
        for (int dz = 0; dz < step; dz++) for (int dx = 0; dx < step; dx++) counts[cells[(z + dz) * 32 + x + dx]]++;
        return color(counts, (long) step * step);
    }
}
