package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;

public record HunterAtlasTarget(Kind kind, HunterAtlasData.Mark mark, HunterAtlasData.Line line, long cell) {
    private static final int CHUNK_BLOCKS = 16;
    private static final int CHUNK_CENTER = 8;

    public enum Kind { MARK, BRANCH, TRAIL_CELL, LOOK_POINT, EMPTY }

    public static HunterAtlasTarget ofMark(HunterAtlasData.Mark mark) { return new HunterAtlasTarget(Kind.MARK, mark, null, mark.cell()); }

    static HunterAtlasTarget ofBranch(HunterAtlasData.Line line, long cell) { return new HunterAtlasTarget(Kind.BRANCH, null, line, cell); }

    static HunterAtlasTarget trailCell(long cell) { return new HunterAtlasTarget(Kind.TRAIL_CELL, null, null, cell); }

    static HunterAtlasTarget lookPoint(long cell) { return new HunterAtlasTarget(Kind.LOOK_POINT, null, null, cell); }

    static HunterAtlasTarget empty(long cell) { return new HunterAtlasTarget(Kind.EMPTY, null, null, cell); }

    public String title() {
        return switch (kind) {
            case MARK -> markTitle();
            case BRANCH, TRAIL_CELL -> "Trail";
            case LOOK_POINT -> "Look point";
            case EMPTY -> null;
        };
    }

    private String markTitle() {
        if (mark.id().startsWith(HunterAtlas.EXIT_PREFIX)) return "Exit point";
        return switch (mark.marker()) {
            case BOT_PORTAL, USER_PORTAL, PORTAL, USED_PORTAL -> "Portal";
            default -> mark.marker().label;
        };
    }

    public String hoverLabel(String terrain) {
        return switch (kind) {
            case MARK -> markTitle();
            case BRANCH, TRAIL_CELL, EMPTY -> terrain;
            case LOOK_POINT -> "Point to look at | " + terrain;
        };
    }

    public int blockX() { return HunterCell.x(cell) * CHUNK_BLOCKS + CHUNK_CENTER; }

    public int blockZ() { return HunterCell.z(cell) * CHUNK_BLOCKS + CHUNK_CENTER; }
}
