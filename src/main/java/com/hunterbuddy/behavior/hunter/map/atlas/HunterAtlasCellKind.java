package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;

public enum HunterAtlasCellKind {
    UNKNOWN(0), KNOWN(HunterMapTheme.TERRAIN_KNOWN), MODERN_TRAIL(HunterMapTheme.TERRAIN_MODERN_TRAIL),
    MODERN_RECEIVED(HunterMapTheme.TERRAIN_MODERN_RECEIVED), MODERN_FLOWN(HunterMapTheme.TERRAIN_MODERN_FLOWN),
    OLD_TRAIL(HunterMapTheme.TERRAIN_OLD_TRAIL), OLD_RECEIVED(HunterMapTheme.TERRAIN_OLD_RECEIVED), OLD_FLOWN(HunterMapTheme.TERRAIN_OLD_FLOWN),
    FRESH_OTHER(HunterMapTheme.TERRAIN_FRESH_OTHER), MIXED(0), DECORATION(0);

    private static final HunterAtlasCellKind[] PALETTE = {UNKNOWN, KNOWN, MODERN_TRAIL, MODERN_RECEIVED, MODERN_FLOWN, OLD_TRAIL, OLD_RECEIVED, OLD_FLOWN, FRESH_OTHER};
    private final int color;

    HunterAtlasCellKind(int color) { this.color = color; }

    public int color() { return color; }
    public int index() { return ordinal(); }
    static int paletteSize() { return PALETTE.length; }
    static HunterAtlasCellKind at(int index) { return PALETTE[index]; }

    static HunterAtlasCellKind of(long[] counts) {
        HunterAtlasCellKind found = UNKNOWN;
        for (var kind : PALETTE) {
            if (kind == UNKNOWN || counts[kind.index()] == 0) continue;
            if (found != UNKNOWN) return MIXED;
            found = kind;
        }
        return found;
    }

    static HunterAtlasCellKind of(int[] counts) {
        HunterAtlasCellKind found = UNKNOWN;
        for (var kind : PALETTE) {
            if (kind == UNKNOWN || counts[kind.index()] == 0) continue;
            if (found != UNKNOWN) return MIXED;
            found = kind;
        }
        return found;
    }
}
