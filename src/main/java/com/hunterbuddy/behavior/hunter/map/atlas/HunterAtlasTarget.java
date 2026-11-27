package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;

public record HunterAtlasTarget(Kind kind, HunterAtlasData.Mark mark, HunterAtlasData.Line line, long cell) {
    private static final int CHUNK_BLOCKS = 16;
    private static final int CHUNK_CENTER = 8;

    public enum Kind { MARK, BRANCH, TRAIL_CELL, EMPTY }

    static HunterAtlasTarget ofMark(HunterAtlasData.Mark mark) { return new HunterAtlasTarget(Kind.MARK, mark, null, mark.cell()); }

    static HunterAtlasTarget ofBranch(HunterAtlasData.Line line, long cell) { return new HunterAtlasTarget(Kind.BRANCH, null, line, cell); }

    static HunterAtlasTarget trailCell(long cell) { return new HunterAtlasTarget(Kind.TRAIL_CELL, null, null, cell); }

    static HunterAtlasTarget empty(long cell) { return new HunterAtlasTarget(Kind.EMPTY, null, null, cell); }

    public int blockX() { return HunterCell.x(cell) * CHUNK_BLOCKS + CHUNK_CENTER; }

    public int blockZ() { return HunterCell.z(cell) * CHUNK_BLOCKS + CHUNK_CENTER; }
}
