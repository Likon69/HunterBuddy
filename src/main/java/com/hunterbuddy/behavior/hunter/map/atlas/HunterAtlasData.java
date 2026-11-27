package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class HunterAtlasData {
    static final int REGION_CHUNKS = 32;
    static final double[] DETAIL_CHUNKS = {1, 4, 16, 64};
    private HunterAtlasData() {}

    public enum Kind { BRANCH, ROUTE, CROSSING }
    public enum State { KNOWN, CLOSED, FRONTIER }
    public enum Marker {
        BOT_PORTAL(0xffba7bff, "Bot portal"), USER_PORTAL(0xffff9838, "User portal"), PORTAL(0xffddbaff, "Seen portal"), USED_PORTAL(0xffc9a7e8, "Seen portal (used)"),
        CANDIDATE(0xff42ded1, "Interest point"), CHECK(0xffff8ac6, "Check"), CLOSED(0xffff4545, "Closed end"),
        FRONTIER(0xffffdf45, "Frontier"), JUNCTION(0xffc0c9d2, "Junction"), BASE(0xffff2a2a, "Found base"),
        TURN_BACK(0xffff9f43, "Turned back");

        public final int color;
        public final String label;
        Marker(int color, String label) { this.color = color; this.label = label; }

        public boolean portal() {
            return switch (this) {
                case BOT_PORTAL, USER_PORTAL, PORTAL, USED_PORTAL -> true;
                default -> false;
            };
        }
    }

    public enum Role {
        ACTIVE(0xff36ff70, "Active"), TO_EXPLORE(0xffffd24a, "To explore"), EXPLORED(0xff6f8296, "Explored"), PARKED(0xffff9b52, "Parked"),
        RETURN(0xff4de1ff, "Return"), ROUTE(0xff85daff, "Bot route"), TRANSIT(0xff85daff, "Transit link"), RETRACED(0xffff7a7a, "Flown again"), CROSSING(0xffc69bff, "Crossing");

        final int color;
        public final String label;
        Role(int color, String label) { this.color = color; this.label = label; }
    }

    public record Activity(String bot, String stage, String waiting, String target, boolean search, String portal, int requestTicks) {
        static final Activity IDLE = new Activity("", "", "", null, false, "", 0);

        static Activity elsewhere(String bot) { return new Activity(bot, "", "", null, false, "", 0); }
    }

    record Fates(Set<String> parked, Set<String> ended) {
        static final Fates NONE = new Fates(Set.of(), Set.of());
    }

    public record Summary(double blocks, State state) {}
    public record Line(String id, Kind kind, List<List<List<Long>>> levels, Summary summary) {}
    public record Mark(String id, Marker marker, long cell) {}
    record Tile(Map<String, Line> lines, Map<String, Mark> marks) {
        Tile { lines = Map.copyOf(lines); marks = Map.copyOf(marks); }
        static Tile empty() { return new Tile(Map.of(), Map.of()); }
    }
    public record Bounds(double minX, double minZ, double maxX, double maxZ) {
        boolean contains(long tile) {
            int x = HunterCell.x(tile);
            int z = HunterCell.z(tile);
            return (x + 1.0) * REGION_CHUNKS >= minX && x * (double) REGION_CHUNKS <= maxX
                && (z + 1.0) * REGION_CHUNKS >= minZ && z * (double) REGION_CHUNKS <= maxZ;
        }
    }

    static long tile(long cell) { return HunterCell.key(Math.floorDiv(HunterCell.x(cell), REGION_CHUNKS), Math.floorDiv(HunterCell.z(cell), REGION_CHUNKS)); }
}
