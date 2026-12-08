package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.perception.found.HunterFoundSite;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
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
        BOT_PORTAL(HunterMapTheme.PORTAL_BOT, "Bot portal (built)", "H"), USER_PORTAL(HunterMapTheme.PORTAL_USER, "User portal", "U"),
        PORTAL(HunterMapTheme.PORTAL_SEEN, "Seen portal", "P"), USED_PORTAL(HunterMapTheme.PORTAL_USED, "Bot portal (borrowed)", "P"),
        CANDIDATE(0xff42ded1, "Interest point", "", "I"), CLOSED(0xffff4545, "Closed end", "", "C"),
        FRONTIER(0xffffdf45, "Frontier", "", "F"), JUNCTION(0xffc0c9d2, "Junction", "", "J"), BASE(0xffff2a2a, "Found base", "", "B"),
        REFUSED_BOT_PORTAL(HunterMapTheme.PORTAL_REFUSED, "Refused bot portal (built)", "H"), REFUSED_USER_PORTAL(HunterMapTheme.PORTAL_REFUSED, "Refused user portal", "U"),
        REFUSED_PORTAL(HunterMapTheme.PORTAL_REFUSED, "Refused seen portal", "P"), REFUSED_USED_PORTAL(HunterMapTheme.PORTAL_REFUSED, "Refused bot portal (borrowed)", "P");

        public final int color;
        public final String label;
        public final String letter;
        public final String tag;
        Marker(int color, String label, String letter) { this(color, label, letter, letter); }
        Marker(int color, String label, String letter, String tag) { this.color = color; this.label = label; this.letter = letter; this.tag = tag; }

        public boolean portal() { return !letter.isEmpty(); }

        public boolean refused() {
            return switch (this) {
                case REFUSED_BOT_PORTAL, REFUSED_USER_PORTAL, REFUSED_PORTAL, REFUSED_USED_PORTAL -> true;
                default -> false;
            };
        }

        public boolean used() { return this == USED_PORTAL || this == REFUSED_USED_PORTAL; }

        public Marker refusedKind() {
            return switch (this) {
                case BOT_PORTAL -> REFUSED_BOT_PORTAL;
                case USER_PORTAL -> REFUSED_USER_PORTAL;
                case PORTAL -> REFUSED_PORTAL;
                case USED_PORTAL -> REFUSED_USED_PORTAL;
                default -> this;
            };
        }
    }

    public enum Role {
        ACTIVE(0xff36ff70, "Active"), TO_EXPLORE(0xffffd24a, "To explore"), EXPLORED(0xff6f8296, "Explored"), PARKED(0xffff9b52, "Parked"),
        RETURN(0xff4de1ff, "Return"), ROUTE(0xff85daff, "Bot route"), TRANSIT(0xff85daff, "Transit link"), CROSSING(0xffc69bff, "Crossing");

        public final int color;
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
    public record Mark(String id, Marker marker, long cell) {
        public static final int STASH_COLOR = 0xffff9a2a;
        public static final String STASH_LABEL = "Found stash";
        private static final String STASH_ID = "found:FOUND_" + HunterFoundSite.Kind.STASH + " ";

        public boolean stash() { return marker == Marker.BASE && id.startsWith(STASH_ID); }

        public String label() { return stash() ? STASH_LABEL : marker.label; }

        public int color() { return stash() ? STASH_COLOR : marker.color; }
    }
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
