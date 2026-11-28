package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;

public enum HunterAtlasCellKind {
    UNKNOWN(0), KNOWN(HunterMapTheme.TERRAIN_KNOWN), MODERN_TRAIL(HunterMapTheme.TERRAIN_MODERN_TRAIL),
    MODERN_RECEIVED(HunterMapTheme.TERRAIN_MODERN_RECEIVED), MODERN_FLOWN(HunterMapTheme.TERRAIN_MODERN_FLOWN),
    OLD_TRAIL(HunterMapTheme.TERRAIN_OLD_TRAIL), OLD_RECEIVED(HunterMapTheme.TERRAIN_OLD_RECEIVED), OLD_FLOWN(HunterMapTheme.TERRAIN_OLD_FLOWN),
    FRESH_OTHER(HunterMapTheme.TERRAIN_FRESH_OTHER), MIXED(0), DECORATION(0);

    private static final HunterAtlasCellKind[] PALETTE = {UNKNOWN, KNOWN, MODERN_TRAIL, MODERN_RECEIVED, MODERN_FLOWN, OLD_TRAIL, OLD_RECEIVED, OLD_FLOWN, FRESH_OTHER};
    private static final int OLD_TRAIL_BAND = HunterAtlasBandColor.carried(HunterMapTheme.TERRAIN_MODERN_TRAIL, HunterMapTheme.MINIMAP_TRAIL_BAND, HunterMapTheme.TERRAIN_OLD_TRAIL);
    private static final int OLD_RECEIVED_BAND = HunterAtlasBandColor.carried(HunterMapTheme.TERRAIN_MODERN_RECEIVED, HunterMapTheme.MINIMAP_RECEIVED_BAND, HunterMapTheme.TERRAIN_OLD_RECEIVED);
    private static final int OLD_FLOWN_BAND = HunterAtlasBandColor.carried(HunterMapTheme.TERRAIN_MODERN_FLOWN, HunterMapTheme.MINIMAP_FLOWN_BAND, HunterMapTheme.TERRAIN_OLD_FLOWN);
    private final int color;

    HunterAtlasCellKind(int color) { this.color = color; }

    public int color() { return color; }
    public int minimapColor(int source) {
        return switch (this) {
            case MODERN_TRAIL, OLD_TRAIL -> HunterMapTheme.MINIMAP_TRAIL_BAND;
            case MODERN_RECEIVED, OLD_RECEIVED -> HunterMapTheme.MINIMAP_RECEIVED_BAND;
            case MODERN_FLOWN, OLD_FLOWN -> HunterMapTheme.MINIMAP_FLOWN_BAND;
            case UNKNOWN, KNOWN, FRESH_OTHER, MIXED, DECORATION -> source;
        };
    }
    public int bandColor(int source) {
        return switch (this) {
            case OLD_TRAIL -> OLD_TRAIL_BAND;
            case OLD_RECEIVED -> OLD_RECEIVED_BAND;
            case OLD_FLOWN -> OLD_FLOWN_BAND;
            default -> minimapColor(source);
        };
    }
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
