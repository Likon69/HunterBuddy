package com.hunterbuddy.behavior.hunter;

import java.util.List;
import java.util.Map;

final class HunterAtlasData {
    static final int REGION_CHUNKS = 32;
    static final double[] DETAIL_CHUNKS = {1, 4, 16, 64};
    private HunterAtlasData() {}

    enum Kind { BRANCH, ROUTE, CROSSING }
    enum State { KNOWN, CLOSED, FRONTIER }
    enum Marker {
        BOT_PORTAL(0xffba7bff, "Bot portal"), USER_PORTAL(0xffff9838, "User portal"), PORTAL(0xffddbaff, "Seen portal"),
        CANDIDATE(0xff42ded1, "Base candidate"), CHECK(0xffff8ac6, "Check"), CLOSED(0xffff4545, "Closed end"),
        FRONTIER(0xffffdf45, "Frontier"), JUNCTION(0xffc0c9d2, "Junction");

        final int color;
        final String label;
        Marker(int color, String label) { this.color = color; this.label = label; }
    }

    record Summary(double blocks, State state) {}
    record Line(String id, Kind kind, List<List<List<Long>>> levels, Summary summary) {}
    record Mark(String id, Marker marker, long cell) {}
    record Tile(Map<String, Line> lines, Map<String, Mark> marks) {
        Tile { lines = Map.copyOf(lines); marks = Map.copyOf(marks); }
        static Tile empty() { return new Tile(Map.of(), Map.of()); }
    }
    record Bounds(double minX, double minZ, double maxX, double maxZ) {
        boolean contains(long tile) {
            int x = HunterCell.x(tile);
            int z = HunterCell.z(tile);
            return (x + 1.0) * REGION_CHUNKS >= minX && x * (double) REGION_CHUNKS <= maxX
                && (z + 1.0) * REGION_CHUNKS >= minZ && z * (double) REGION_CHUNKS <= maxZ;
        }
    }

    static long tile(long cell) { return HunterCell.key(Math.floorDiv(HunterCell.x(cell), REGION_CHUNKS), Math.floorDiv(HunterCell.z(cell), REGION_CHUNKS)); }
}
