package com.hunterbuddy.behavior.hunter.spatial;

public record HunterCellKnowledge(State state, Source source, ChunkEra era) {
    public enum State { TRAIL, OUTSIDE, UNKNOWN, PENDING, FRESH }
    public enum Source { XAERO_OLD, XAERO_STORED, XAERO_FRESH, PALETTE, LOADED, UNOBSERVED }
    public boolean fresh() { return era == ChunkEra.MODERN_FRESH_MINE || era == ChunkEra.MODERN_FRESH_OTHER; }
    public boolean trail() { return state == State.TRAIL; }
    public boolean open() { return state == State.UNKNOWN || state == State.PENDING; }
}
