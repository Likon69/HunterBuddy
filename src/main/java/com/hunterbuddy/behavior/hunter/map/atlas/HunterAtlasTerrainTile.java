package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGridBits;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

public final class HunterAtlasTerrainTile {
    static final byte UNKNOWN = 0;
    static final byte OUTSIDE = 1;
    static final byte TRAIL = 2;
    static final byte COVERED = 3;
    static final byte FLOWN = 4;
    static final byte AGE_NONE = 0;
    static final byte AGE_OLD = 1;
    static final byte AGE_MODERN = 2;
    static final byte AGE_FRESH = 3;
    private static final int OLD_SHIFT = 3;
    private static final int FRESH_COLOR = HunterAtlasCellKind.FRESH_OTHER.index();
    static final int PALETTE = HunterAtlasCellKind.paletteSize();
    private final long key;
    private final byte[] cells;
    private final byte[] ages;
    private final List<List<Rect>> levels;
    private final int[] counts;

    record Rect(double x, double z, double width, double height, int color, int band, HunterAtlasCellKind kind) {
        Rect(double x, double z, double width, double height, int color, HunterAtlasCellKind kind) { this(x, z, width, height, color, kind.bandColor(color), kind); }
    }
    private record Paint(int color, int band, HunterAtlasCellKind kind) {}
    static final ToIntFunction<HunterAtlasCellKind> VIVID = HunterAtlasCellKind::color;
    static final ToIntFunction<HunterAtlasCellKind> BAND = kind -> kind.bandColor(kind.color());
    private record Run(int x, int width, Paint paint) {}

    HunterAtlasTerrainTile(long key, byte[] cells) { this(key, cells, new byte[cells.length]); }

    HunterAtlasTerrainTile(long key, byte[] cells, byte[] ages) {
        this.key = key;
        this.cells = cells.clone();
        this.ages = ages.clone();
        counts = new int[PALETTE];
        for (int index = 0; index < cells.length; index++) counts[palette(cells[index], ages[index])]++;
        List<List<Rect>> built = new ArrayList<>();
        for (int step = 1; step <= HunterRegion.CHUNKS; step *= 2) built.add(build(step));
        levels = List.copyOf(built);
    }

    long key() { return key; }

    int strongestPalette() {
        for (byte state = FLOWN; state >= TRAIL; state--) {
            if (counts[state] > 0) return state;
            if (counts[state + OLD_SHIFT] > 0) return state + OLD_SHIFT;
        }
        return UNKNOWN;
    }

    static int stronger(int first, int second) {
        int firstState = first > FLOWN ? first - OLD_SHIFT : first, secondState = second > FLOWN ? second - OLD_SHIFT : second;
        return firstState > secondState || firstState == secondState && first < second ? first : second;
    }
    byte[] cells() { return cells.clone(); }
    byte[] ages() { return ages.clone(); }
    byte cell(int index) { return cells[index]; }
    byte age(int index) { return ages[index]; }
    String describe(int index) { return label(cells[index], ages[index]); }

    static int palette(byte state, byte age) {
        if (state == OUTSIDE) return age == AGE_FRESH ? FRESH_COLOR : OUTSIDE;
        return age == AGE_OLD && state >= TRAIL ? state + OLD_SHIFT : state;
    }

    static byte age(ChunkEra era) {
        return switch (era) {
            case OLD_112 -> AGE_OLD;
            case MODERN_STORED -> AGE_MODERN;
            case MODERN_FRESH_OTHER -> AGE_FRESH;
            default -> AGE_NONE;
        };
    }

    public static int swatch(HunterAtlasCellKind kind) { return kind.bandColor(kind.color()); }

    static byte[] forgotten(long key, byte[] cells, HunterGridBits.Rect zone) {
        byte[] lowered = cells.clone();
        boolean changed = false;
        for (int index = 0; index < lowered.length; index++) {
            if (lowered[index] <= TRAIL || !zone.contains(HunterCell.x(key) * HunterRegion.CHUNKS + index % HunterRegion.CHUNKS,
                HunterCell.z(key) * HunterRegion.CHUNKS + index / HunterRegion.CHUNKS)) continue;
            lowered[index] = TRAIL;
            changed = true;
        }
        return changed ? lowered : null;
    }

    static void merge(byte[] cells, byte[] ages, HunterAtlasTerrainTile previous) {
        for (int index = 0; index < cells.length; index++) {
            if (cells[index] == UNKNOWN) {
                cells[index] = previous.cell(index);
                ages[index] = previous.age(index);
                continue;
            }
            if (cells[index] >= TRAIL && previous.cell(index) >= TRAIL) cells[index] = (byte) Math.max(cells[index], previous.cell(index));
            if (ages[index] == AGE_NONE) ages[index] = previous.age(index);
        }
    }

    static String label(byte state, byte age) {
        String suffix = switch (age) {
            case AGE_OLD -> " | Old 1.12";
            case AGE_MODERN -> " | Modern";
            case AGE_FRESH -> " | Fresh, loaded by another player";
            default -> "";
        };
        return label(state) + suffix;
    }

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

    static int color(int[] counts, long area, ToIntFunction<HunterAtlasCellKind> palette) {
        long[] values = new long[counts.length];
        for (int state = 0; state < counts.length; state++) values[state] = counts[state];
        return color(values, area, palette);
    }

    static int color(long[] counts, long area, ToIntFunction<HunterAtlasCellKind> palette) {
        long known = 0, red = 0, green = 0, blue = 0;
        for (int state = OUTSIDE; state < PALETTE; state++) {
            known += counts[state];
            int color = palette.applyAsInt(HunterAtlasCellKind.at(state));
            red += (long) (color >> 16 & 255) * counts[state];
            green += (long) (color >> 8 & 255) * counts[state];
            blue += (long) (color & 255) * counts[state];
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
                Paint paint = block(x, z, step);
                int end = x + step;
                while (end < HunterRegion.CHUNKS && block(end, z, step).equals(paint)) end += step;
                if (paint.color() != 0) {
                    Run run = new Run(x, end - x, paint);
                    Rect prior = previous.remove(run);
                    row.put(run, prior == null ? new Rect(HunterCell.x(key) * 32.0 + x, HunterCell.z(key) * 32.0 + z, end - x, step, paint.color(), paint.band(), paint.kind())
                        : new Rect(prior.x(), prior.z(), prior.width(), prior.height() + step, paint.color(), paint.band(), paint.kind()));
                }
                x = end;
            }
            rectangles.addAll(previous.values());
            previous = row;
        }
        rectangles.addAll(previous.values());
        return List.copyOf(rectangles);
    }

    private Paint block(int x, int z, int step) {
        int[] counts = new int[PALETTE];
        for (int dz = 0; dz < step; dz++) for (int dx = 0; dx < step; dx++) {
            int index = (z + dz) * 32 + x + dx;
            counts[palette(cells[index], ages[index])]++;
        }
        return new Paint(color(counts, (long) step * step, VIVID), color(counts, (long) step * step, BAND), HunterAtlasCellKind.of(counts));
    }
}
