package com.hunterbuddy.behavior.hunter.spatial;

public enum ChunkEra {
    OLD_112, MODERN_STORED, MODERN_FRESH_MINE, MODERN_FRESH_OTHER, MODERN_UNCERTAIN, UNSEEN;

    public boolean trail() { return this == OLD_112 || this == MODERN_STORED; }
}
